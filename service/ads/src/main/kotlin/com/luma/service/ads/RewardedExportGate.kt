package com.luma.service.ads

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class GateState { Idle, Loading, Showing, Rewarded, Failed }

/** Rewarded-ad gate in front of export. A real SDK implementation can replace the simulated one. */
interface RewardedExportGate {
    val state: StateFlow<GateState>

    /** Returns true when the user earned the reward and the export may proceed. */
    suspend fun requestReward(): Boolean

    fun reset()
}

/** Simulated ad: short loading delay, then reward. Failure paths are covered by [failNext]. */
class SimulatedRewardedExportGate(var failNext: Boolean = false) : RewardedExportGate {
    private val _state = MutableStateFlow(GateState.Idle)
    override val state: StateFlow<GateState> = _state

    override suspend fun requestReward(): Boolean {
        _state.value = GateState.Loading
        delay(600)
        if (failNext) {
            failNext = false
            _state.value = GateState.Failed
            return false
        }
        _state.value = GateState.Showing
        delay(1200)
        _state.value = GateState.Rewarded
        return true
    }

    override fun reset() {
        _state.value = GateState.Idle
    }
}
