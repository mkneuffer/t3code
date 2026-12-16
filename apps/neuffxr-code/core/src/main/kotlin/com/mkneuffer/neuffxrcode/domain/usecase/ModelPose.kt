package com.mkneuffer.neuffxrcode.domain.usecase

/** Where a model sits in its volume, as changed by the hands: metres, a scale factor, degrees. */
data class ModelPose(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val scale: Float = 1f,
    val yawDegrees: Float = 0f,
)

object ModelPoses {
    /** A model opens with its longest side this long, whatever units it was made in. */
    const val OPENING_SIZE_METRES = 0.3f
    const val MIN_SCALE = 0.3f
    const val MAX_SCALE = 3f
    /** How far the model may be carried from where it opened, so it cannot be lost. */
    const val REACH_METRES = 0.6f

    /** The factor that brings a model whose longest side is [longestSide] to the opening size. */
    fun fitScale(longestSide: Float): Float = if (longestSide > 0f) OPENING_SIZE_METRES / longestSide else 1f

    /** One hand carries; two hands also scale and turn. Values are changes since the last event. */
    fun move(
        pose: ModelPose,
        dx: Float = 0f,
        dy: Float = 0f,
        dz: Float = 0f,
        scaleBy: Float = 1f,
        yawByDegrees: Float = 0f,
    ): ModelPose = pose.copy(
        x = (pose.x + dx).coerceIn(-REACH_METRES, REACH_METRES),
        y = (pose.y + dy).coerceIn(-REACH_METRES, REACH_METRES),
        z = (pose.z + dz).coerceIn(-REACH_METRES, REACH_METRES),
        scale = (pose.scale * scaleBy).coerceIn(MIN_SCALE, MAX_SCALE),
        yawDegrees = (pose.yawDegrees + yawByDegrees) % 360f,
    )
}
