package com.luma.core.workflow

import com.luma.core.model.camera.EffectConfig
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 指代原始拍摄照片的伪节点 ID。 */
const val PHOTO = "photo"

/** 素材填充方式枚举。 */
enum class AssetFit { COVER, CONTAIN, STRETCH }

/** 图层混合模式枚举。 */
enum class BlendMode { NORMAL, SCREEN, ADD, MULTIPLY }

/** 叠加层锚点定位参考系：画布或主体包围盒。 */
enum class Placement { CANVAS, SUBJECT }

/** 发送给图像模型的拍摄图像裁剪/抠图策略，决定保留多少用户视觉特征与输入范围。 */
enum class AIInputMode {
    /** 人脸区域裁剪；若未检测到人脸，则回退为透明背景的人像抠图。 */
    FACE_CROP,
    /** 从背景中完整抠出的人像。 */
    PERSON_CUTOUT,
    /** 完整的原始拍摄图像，不做分割或裁剪。 */
    FULL_PHOTO,
}

/** 相机工作流执行模式：`AI_CREATIVE` 将配置好的输入发送给图像模型；`LOCAL_STICKER` 在端侧运行节点图。 */
enum class CameraWorkflowMode { AI_CREATIVE, LOCAL_STICKER }

/** 保存在 `camera_profile.config_json` 中的有序节点工作流；[output] 指定最终输出帧对应的节点 ID。 */
@Serializable
data class CameraWorkflow(
    val version: Int = 1,
    val nodes: List<WorkflowNode>,
    val output: String,
    val mode: CameraWorkflowMode = CameraWorkflowMode.LOCAL_STICKER,
    val generationPrompt: String? = null,
    val referenceImageAssetId: Long? = null,
    /** 仅用于 `AI_CREATIVE` 模式：当相机没有模板参考图时使用的纯提示词资源包键名。 */
    val promptPackKey: String? = null,
    /** 是否将可选参考图作为第二路 AI 输入发送；为 null 时根据参考图是否存在自动推断。 */
    val includeReferenceImage: Boolean? = null,
    /** 可选的分割/裁剪策略；各相机从工作流配置中选择对应模式。 */
    val aiInputMode: AIInputMode = AIInputMode.FACE_CROP,
    /** 可选的精灵图网格布局，用于指示模型生成多帧动画表。 */
    val sprite: SpriteSheet? = null,
    /** 是否将生成的网格图切分为单帧；为 null 且存在网格配置时默认为 true。 */
    val splitSpriteSheet: Boolean? = null,
    /** 是否将结果编码为 GIF；为 null 且存在网格配置时默认为 true。 */
    val encodeGif: Boolean? = null,
) {
    /** 实际是否应附带参考图。 */
    val shouldIncludeReferenceImage: Boolean get() = includeReferenceImage ?: (referenceImageAssetId != null)
    /** 实际是否应切分精灵图网格。 */
    val shouldSplitSpriteSheet: Boolean get() = splitSpriteSheet ?: (sprite != null)
    /** 实际是否应编码输出为 GIF。 */
    val shouldEncodeGif: Boolean get() = encodeGif ?: (sprite != null)
}

/** 生成的动画精灵图网格布局；帧顺序为从左到右、从上到下。 */
@Serializable
data class SpriteSheet(
    val rows: Int,
    val columns: Int,
    /** 每帧的显示时长（毫秒）。 */
    val frameMs: Int = 140,
    /** 可选的单帧像素宽度；与 [frameHeight] 同时设置时用于约束精确的帧比例。 */
    val frameWidth: Int? = null,
    /** 可选的单帧像素高度；与 [frameWidth] 同时设置时用于约束精确的帧比例。 */
    val frameHeight: Int? = null,
) {
    /** 网格中的总帧数。 */
    val frameCount: Int get() = rows * columns
}

/** 工作流节点基接口，每个节点都有唯一 [id] 与依赖的输入节点 ID 列表 [inputs]。 */
@Serializable
sealed interface WorkflowNode {
    val id: String
    val inputs: List<String>
}

/** 从 [PHOTO] 中分割人像主体，生成带透明背景的图层。 */
@Serializable
@SerialName("subject")
data class SubjectNode(
    override val id: String,
    override val inputs: List<String> = listOf(PHOTO),
) : WorkflowNode

/** 放置生成或选取的素材；作为图层源节点，没有前置输入。 */
@Serializable
@SerialName("asset")
data class AssetNode(
    override val id: String,
    val assetId: Long,
    val fit: AssetFit = AssetFit.COVER,
    override val inputs: List<String> = emptyList(),
) : WorkflowNode

/** 从主体轮廓向外扩散光晕效果。 */
@Serializable
@SerialName("glow")
data class GlowNode(
    override val id: String,
    override val inputs: List<String>,
    /** 光晕颜色（0xRRGGBB）。 */
    val color: Int,
    /** 扩散半径，取值范围 0.005..0.15（相对短边的比例）。 */
    val radius: Float,
    /** 光晕强度，取值范围 0..1。 */
    val strength: Float,
) : WorkflowNode

/** 将第二个输入（顶层）合成到第一个输入（底层）之上。 */
@Serializable
@SerialName("blend")
data class BlendNode(
    override val id: String,
    override val inputs: List<String>,
    val mode: BlendMode = BlendMode.NORMAL,
    /** 不透明度，取值范围 0..1。 */
    val opacity: Float = 1f,
    /** 锚点定位参考系：相对于画布或主体包围盒。 */
    val placement: Placement = Placement.CANVAS,
    /** 水平锚点位置，取值范围 0..1。 */
    val anchorX: Float = 0.5f,
    /** 垂直锚点位置，取值范围 0..1。 */
    val anchorY: Float = 0.5f,
    /** 缩放比例，取值范围 0.05..4。 */
    val scale: Float = 1f,
    /** 旋转角度（度），取值范围 -180..180。 */
    val rotationDeg: Float = 0f,
    /**
     * 当以 NORMAL 模式将主体抠图混合到背景上时，是否启用自然边缘协调处理
     * （羽化与去溢色遮罩、色彩匹配、边缘溢光包裹以及柔和地面阴影）。
     */
    val harmonize: Boolean = true,
) : WorkflowNode

/** 应用调色滤镜，其参数复用现有的 [EffectConfig]。 */
@Serializable
@SerialName("grade")
data class GradeNode(
    override val id: String,
    override val inputs: List<String>,
    val effect: EffectConfig,
) : WorkflowNode
