package com.luma.core.ui.ads

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class AdResult { EARNED, SKIPPED, UNAVAILABLE }

fun interface RewardedAds {
    suspend fun play(): AdResult
}

val LocalRewardedAds = staticCompositionLocalOf<RewardedAds> { RewardedAds { AdResult.UNAVAILABLE } }

/** The screen ViewModel owns the selection and the pending reward across Activity recreation. */
class RewardGate<T : Any>(private val scope: CoroutineScope) {
    internal enum class Phase { CONFIRM, LOADING, SKIPPED, UNAVAILABLE, EARNED, APPLYING, RETRY_ACTION }

    var target by mutableStateOf<T?>(null)
        private set
    internal var phase by mutableStateOf(Phase.CONFIRM)
        private set
    private var attempt: Job? = null

    fun request(value: T) {
        if (target != null) return
        target = value
        phase = Phase.CONFIRM
    }

    internal fun dismiss() {
        if (phase == Phase.APPLYING || phase == Phase.EARNED) return
        attempt?.cancel()
        target = null
    }

    internal fun confirm(ads: RewardedAds) {
        if (target == null) return
        when (phase) {
            Phase.RETRY_ACTION -> {
                phase = Phase.EARNED
                return
            }
            Phase.CONFIRM, Phase.SKIPPED, Phase.UNAVAILABLE -> phase = Phase.LOADING
            else -> return
        }
        attempt = scope.launch {
            val result = try {
                ads.play()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                AdResult.UNAVAILABLE
            }
            if (!isActive) return@launch
            phase = when (result) {
                AdResult.EARNED -> Phase.EARNED
                AdResult.SKIPPED -> Phase.SKIPPED
                AdResult.UNAVAILABLE -> Phase.UNAVAILABLE
            }
        }
    }

    internal fun applyReward(action: (T, (Boolean) -> Unit) -> Unit) {
        val selected = target ?: return
        if (phase != Phase.EARNED) return
        phase = Phase.APPLYING
        var finished = false
        action(selected) { success ->
            if (!finished) {
                finished = true
                if (success) target = null else phase = Phase.RETRY_ACTION
            }
        }
    }
}
