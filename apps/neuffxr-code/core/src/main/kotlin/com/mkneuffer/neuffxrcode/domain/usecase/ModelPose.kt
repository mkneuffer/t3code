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
    /** A model opens with its longest side this long, whatever units it was made in: most of its volume. */
    const val OPENING_SIZE_METRES = 0.8f
    const val MIN_SCALE = 0.3f
    /** At this scale the model fills its volume from wall to wall. */
    const val MAX_SCALE = 1.25f
    /** Half the side of the volume the model lives in. Its walls cut off whatever crosses them. */
    const val VOLUME_HALF_METRES = 0.5f

    /** How far a model of this scale may be carried from the centre and still be whole. */
    fun reach(scale: Float): Float = (VOLUME_HALF_METRES - OPENING_SIZE_METRES * scale / 2).coerceAtLeast(0f)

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
    ): ModelPose {
        val scale = (pose.scale * scaleBy).coerceIn(MIN_SCALE, MAX_SCALE)
        // Growing the model also pulls it back in, so it never ends up through a wall.
        val reach = reach(scale)
        return pose.copy(
            x = (pose.x + dx).coerceIn(-reach, reach),
            y = (pose.y + dy).coerceIn(-reach, reach),
            z = (pose.z + dz).coerceIn(-reach, reach),
            scale = scale,
            yawDegrees = (pose.yawDegrees + yawByDegrees) % 360f,
        )
    }
}
