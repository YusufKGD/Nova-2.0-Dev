/*
 * Clean Nova 2.0 implementation of Minecraft 26.3 boat & raft model geometry and per-tick
 * animation transforms for packet-based custom boat rendering.
 */
package xyz.xenondevs.nova.world.entity.boat

import kotlinx.serialization.Serializable
import net.kyori.adventure.key.Key
import org.joml.Matrix4d
import org.joml.Quaternionf
import org.joml.Vector3d
import org.joml.Vector3f
import org.joml.Vector4d
import xyz.xenondevs.nova.resources.builder.model.Model
import xyz.xenondevs.nova.serialization.kotlinx.KeySerializer
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.sin

/**
 * The four vanilla boat/raft geometry families and their entity texture dimensions.
 */
enum class BoatModelKind(
    val isRaft: Boolean,
    val hasChest: Boolean,
    val textureWidth: Int,
    val textureHeight: Int,
    val vanillaTexturePath: String,
    val hostEntityName: String
) {
    BOAT(false, false, 128, 64, "entity/boat/pale_oak", "PALE_OAK_BOAT"),
    CHEST_BOAT(false, true, 128, 128, "entity/chest_boat/pale_oak", "PALE_OAK_CHEST_BOAT"),
    RAFT(true, false, 128, 64, "entity/boat/bamboo", "BAMBOO_RAFT"),
    CHEST_RAFT(true, true, 128, 128, "entity/chest_boat/bamboo", "BAMBOO_CHEST_RAFT");
    
    val vanillaLookupKey: String get() = "vanilla:${name.lowercase()}"
    
    /**
     * Exact vanilla passenger ride height matching `Boat.rideHeight` (`h / 3`) and `Raft.rideHeight` (`h * 8/9`).
     */
    fun rideHeight(entityHeight: Double): Double =
        if (isRaft) entityHeight * 0.8888889 else entityHeight / 3.0
    
    companion object {
        fun of(raft: Boolean, chest: Boolean): BoatModelKind =
            entries.first { it.isRaft == raft && it.hasChest == chest }
    }
}

/**
 * Pure translation + unit quaternion rotation for an `ItemDisplay` boat piece (scale is always `(1,1,1)`
 * and right rotation is always identity, completely avoiding SVD matrix decomposition artifacts).
 */
internal data class BoatPieceTransform(
    val translation: Vector3f,
    val leftRotation: Quaternionf
)

/**
 * Generated item model keys for a single boat visual skin (`body`, `left_paddle`, `right_paddle`).
 */
@Serializable
internal data class BoatDisplayModels(
    @Serializable(with = KeySerializer::class)
    val body: Key,
    @Serializable(with = KeySerializer::class)
    val leftPaddle: Key,
    @Serializable(with = KeySerializer::class)
    val rightPaddle: Key
)

/**
 * Dynamic per-tick pose values read from an `AbstractBoat` entity for display animation.
 */
internal data class BoatPose(
    val hurtTime: Float,
    val hurtDir: Int,
    val damage: Float,
    val bubbleAngle: Float,
    val underWater: Boolean
) {
    companion object {
        val REST = BoatPose(0f, 1, 0f, 0f, false)
    }
}

/**
 * Builds exact Minecraft 26.3 boat/raft hull and paddle item [Model]s (matching vanilla
 * `BoatModel`, `RaftModel`, and `AbstractBoatRenderer` vertex & UV mapping) and computes
 * matching per-tick `ItemDisplay` transforms.
 */
internal object BoatGeometry {
    
    private const val PI = Math.PI.toFloat()
    private val SIN_TABLE = FloatArray(65536) { sin(it / 10430.378350470453).toFloat() }
    // Exact proper rotation equivalent to AbstractBoatRenderer's scale(-1, -1, 1) * rotateY(+90°):
    // scale(-1, -1, 1) has determinant +1 and equals rotateZ(PI).
    private val MODEL_SPACE_ROT = Quaternionf().rotateZ(PI).rotateY(PI / 2f).normalize()
    // Cancels ItemDisplayRenderer.submitInner's hardcoded poseStack.rotate(Axis.YP, PI).
    private val ITEM_DISPLAY_CANCEL = Quaternionf().rotateY(-PI).normalize()
    
    private data class Cube(
        val u: Int, val v: Int,
        val x: Float, val y: Float, val z: Float,
        val w: Float, val h: Float, val d: Float
    )
    
    private data class Part(
        val cubes: List<Cube>,
        val px: Float, val py: Float, val pz: Float,
        val xRot: Float = 0f, val yRot: Float = 0f, val zRot: Float = 0f
    )
    
    private data class Vertex(val pos: Vector3d, val u: Double, val v: Double)
    
    private val BOAT_HULL = listOf(
        Part(listOf(Cube(0, 0, -14f, -9f, -3f, 28f, 16f, 3f)), 0f, 3f, 1f, xRot = PI / 2f),
        Part(listOf(Cube(0, 19, -13f, -7f, -1f, 18f, 6f, 2f)), -15f, 4f, 4f, yRot = PI * 3f / 2f),
        Part(listOf(Cube(0, 27, -8f, -7f, -1f, 16f, 6f, 2f)), 15f, 4f, 0f, yRot = PI / 2f),
        Part(listOf(Cube(0, 35, -14f, -7f, -1f, 28f, 6f, 2f)), 0f, 4f, -9f, yRot = PI),
        Part(listOf(Cube(0, 43, -14f, -7f, -1f, 28f, 6f, 2f)), 0f, 4f, 9f)
    )
    
    private val RAFT_HULL = listOf(
        Part(
            listOf(
                Cube(0, 0, -14f, -11f, -4f, 28f, 20f, 4f),
                Cube(0, 0, -14f, -9f, -8f, 28f, 16f, 4f)
            ),
            0f, -2.1f, 1f, xRot = PI / 2f
        )
    )
    
    private fun chestParts(y: Float) = listOf(
        Part(listOf(Cube(0, 76, 0f, 0f, 0f, 12f, 8f, 12f)), -2f, y, -6f, yRot = -PI / 2f),
        Part(listOf(Cube(0, 59, 0f, 0f, 0f, 12f, 4f, 12f)), -2f, y - 4f, -6f, yRot = -PI / 2f),
        Part(listOf(Cube(0, 59, 0f, 0f, 0f, 2f, 4f, 1f)), -1f, y - 1f, -1f, yRot = -PI / 2f)
    )
    
    private fun paddleParts(leftU: Int, leftV: Int, rightU: Int, rightV: Int, py: Float) = listOf(
        Part(
            listOf(
                Cube(leftU, leftV, -1f, 0f, -5f, 2f, 2f, 18f),
                Cube(leftU, leftV, -1.001f, -3f, 8f, 1f, 6f, 7f)
            ),
            3f, py, 9f, zRot = PI / 16f
        ),
        Part(
            listOf(
                Cube(rightU, rightV, -1f, 0f, -5f, 2f, 2f, 18f),
                Cube(rightU, rightV, 0.001f, -3f, 8f, 1f, 6f, 7f)
            ),
            3f, py, -9f, yRot = PI, zRot = PI / 16f
        )
    )
    
    private val BOAT_PADDLES = paddleParts(62, 0, 62, 20, -5f)
    private val RAFT_PADDLES = paddleParts(0, 24, 40, 24, -4f)
    
    // Corner lookup matching Minecraft FaceBakery's FaceInfo vertex order (0..3) for each Direction
    private val FACE_CORNERS: Map<Model.Direction, Array<BooleanArray>> = mapOf(
        Model.Direction.DOWN to arrayOf(
            booleanArrayOf(false, false, true),
            booleanArrayOf(false, false, false),
            booleanArrayOf(true, false, false),
            booleanArrayOf(true, false, true)
        ),
        Model.Direction.UP to arrayOf(
            booleanArrayOf(false, true, false),
            booleanArrayOf(false, true, true),
            booleanArrayOf(true, true, true),
            booleanArrayOf(true, true, false)
        ),
        Model.Direction.NORTH to arrayOf(
            booleanArrayOf(true, true, false),
            booleanArrayOf(true, false, false),
            booleanArrayOf(false, false, false),
            booleanArrayOf(false, true, false)
        ),
        Model.Direction.SOUTH to arrayOf(
            booleanArrayOf(false, true, true),
            booleanArrayOf(false, false, true),
            booleanArrayOf(true, false, true),
            booleanArrayOf(true, true, true)
        ),
        Model.Direction.WEST to arrayOf(
            booleanArrayOf(false, true, false),
            booleanArrayOf(false, false, false),
            booleanArrayOf(false, false, true),
            booleanArrayOf(false, true, true)
        ),
        Model.Direction.EAST to arrayOf(
            booleanArrayOf(true, true, true),
            booleanArrayOf(true, false, true),
            booleanArrayOf(true, false, false),
            booleanArrayOf(true, true, false)
        )
    )
    
    fun buildBodyModel(kind: BoatModelKind, textureRef: String): Model {
        val parts = when (kind) {
            BoatModelKind.BOAT -> BOAT_HULL
            BoatModelKind.CHEST_BOAT -> BOAT_HULL + chestParts(-5f)
            BoatModelKind.RAFT -> RAFT_HULL
            BoatModelKind.CHEST_RAFT -> RAFT_HULL + chestParts(-10.1f)
        }
        val elements = parts.flatMap { part ->
            val pose = bodyPose(part)
            part.cubes.map { cube -> buildElement(cube, pose, kind) }
        }
        return Model(
            textures = mapOf("0" to Model.Texture(textureRef)),
            elements = elements
        )
    }
    
    fun buildPaddleModel(kind: BoatModelKind, side: Int, textureRef: String): Model {
        val part = paddlePart(kind, side)
        val identity = Matrix4d()
        val elements = part.cubes.map { cube -> buildElement(cube, identity, kind) }
        return Model(
            textures = mapOf("0" to Model.Texture(textureRef)),
            elements = elements
        )
    }
    
    /**
     * Computes the exact SVD-free `ItemDisplay` translation and unit `leftRotation` for the boat hull,
     * assuming the `ItemDisplay` entity's own `yRot` is set to the boat's `yRot`.
     */
    fun bodyPieceTransform(pose: BoatPose, localOffset: Vector3f = Vector3f()): BoatPieceTransform {
        val rot = hullRotation(pose).mul(ITEM_DISPLAY_CANCEL).normalize()
        return BoatPieceTransform(
            translation = Vector3f(localOffset.x, localOffset.y + 0.375f, localOffset.z),
            leftRotation = rot
        )
    }
    
    /**
     * Computes the exact SVD-free `ItemDisplay` translation and unit `leftRotation` for the left (`side = 0`)
     * or right (`side = 1`) paddle, matching `AbstractBoatRenderer` + `AbstractBoatModel.animatePaddle`.
     */
    fun paddlePieceTransform(
        kind: BoatModelKind,
        side: Int,
        rowingTime: Float,
        pose: BoatPose,
        localOffset: Vector3f = Vector3f()
    ): BoatPieceTransform {
        val part = paddlePart(kind, side)
        val xRot = clampedLerp((sinMth(-rowingTime) + 1f) * 0.5f, -PI / 3f, -PI / 12f)
        var yRot = clampedLerp((sinMth(-rowingTime + 1f) + 1f) * 0.5f, -PI / 4f, PI / 4f)
        if (side == 1) yRot = PI - yRot
        
        val qHull = hullRotation(pose)
        val pivot = Vector3f(part.px / 16f, part.py / 16f, part.pz / 16f)
        MODEL_SPACE_ROT.transform(pivot)
        qHull.transform(pivot)
        
        val rot = Quaternionf(qHull)
            .mul(MODEL_SPACE_ROT)
            .mul(Quaternionf().rotationZYX(part.zRot, yRot, xRot))
            .mul(ITEM_DISPLAY_CANCEL)
            .normalize()
        
        return BoatPieceTransform(
            translation = Vector3f(
                localOffset.x + pivot.x,
                localOffset.y + 0.375f + pivot.y,
                localOffset.z + pivot.z
            ),
            leftRotation = rot
        )
    }
    
    private fun hullRotation(pose: BoatPose): Quaternionf {
        val q = Quaternionf().rotateY(PI)
        if (pose.hurtTime > 0f) {
            val angleDeg = sinMth(pose.hurtTime) * pose.hurtTime * pose.damage / 10f * pose.hurtDir
            q.rotateX(Math.toRadians(angleDeg.toDouble()).toFloat())
        }
        if (!pose.underWater && abs(pose.bubbleAngle) >= 1.0e-5f) {
            q.mul(Quaternionf().setAngleAxis(pose.bubbleAngle * (PI / 180f), 1f, 0f, 1f))
        }
        return q.normalize()
    }
    
    private fun paddlePart(kind: BoatModelKind, side: Int): Part =
        (if (kind.isRaft) RAFT_PADDLES else BOAT_PADDLES)[side]
    
    private fun bodyPose(part: Part): Matrix4d {
        fun quarter(a: Float): Double = round(a / (Math.PI / 2.0)) * (Math.PI / 2.0)
        val m = Matrix4d()
            .scale(-1.0, -1.0, 1.0)
            .rotateY(Math.PI / 2.0)
            .translate(part.px.toDouble(), part.py.toDouble(), part.pz.toDouble())
        if (part.xRot != 0f || part.yRot != 0f || part.zRot != 0f) {
            m.rotateZYX(quarter(part.zRot), quarter(part.yRot), quarter(part.xRot))
        }
        return m
    }
    
    private fun buildElement(cube: Cube, pose: Matrix4d, kind: BoatModelKind): Model.Element {
        val rawPolys = buildCubePolygons(cube)
        val transformedPolys = rawPolys.map { poly ->
            poly.map { v ->
                val p = Vector3d(v.pos)
                pose.transformPosition(p)
                p.add(8.0, 8.0, 8.0)
                Vertex(
                    pos = p,
                    u = v.u * 16.0 / kind.textureWidth,
                    v = v.v * 16.0 / kind.textureHeight
                )
            }
        }
        
        var minX = Double.POSITIVE_INFINITY
        var minY = Double.POSITIVE_INFINITY
        var minZ = Double.POSITIVE_INFINITY
        var maxX = Double.NEGATIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY
        var maxZ = Double.NEGATIVE_INFINITY
        for (poly in transformedPolys) {
            for (v in poly) {
                minX = minOf(minX, v.pos.x); maxX = maxOf(maxX, v.pos.x)
                minY = minOf(minY, v.pos.y); maxY = maxOf(maxY, v.pos.y)
                minZ = minOf(minZ, v.pos.z); maxZ = maxOf(maxZ, v.pos.z)
            }
        }
        val fromArr = doubleArrayOf(snap(minX), snap(minY), snap(minZ))
        val toArr = doubleArrayOf(snap(maxX), snap(maxY), snap(maxZ))
        
        val faces = LinkedHashMap<Model.Direction, Model.Element.Face>(6)
        for (poly in transformedPolys) {
            val dir = classifyFace(poly, fromArr, toArr)
            val [uv, rot] = solveFaceUv(dir, poly, fromArr, toArr)
            faces[dir] = Model.Element.Face(uv = uv, texture = "#0", rotation = rot)
        }
        
        return Model.Element(
            from = Vector3d(fromArr[0], fromArr[1], fromArr[2]),
            to = Vector3d(toArr[0], toArr[1], toArr[2]),
            faces = faces
        )
    }
    
    private fun buildCubePolygons(cube: Cube): List<List<Vertex>> {
        val x0 = cube.x.toDouble(); val y0 = cube.y.toDouble(); val z0 = cube.z.toDouble()
        val x1 = x0 + cube.w; val y1 = y0 + cube.h; val z1 = z0 + cube.d
        val t0 = Vector3d(x0, y0, z0); val t1 = Vector3d(x1, y0, z0)
        val t2 = Vector3d(x1, y1, z0); val t3 = Vector3d(x0, y1, z0)
        val l0 = Vector3d(x0, y0, z1); val l1 = Vector3d(x1, y0, z1)
        val l2 = Vector3d(x1, y1, z1); val l3 = Vector3d(x0, y1, z1)
        
        val w = cube.w.toDouble(); val h = cube.h.toDouble(); val d = cube.d.toDouble()
        val u0 = cube.u.toDouble()
        val u1 = u0 + d
        val u2 = u1 + w
        val u22 = u2 + w
        val u3 = u2 + d
        val u4 = u3 + w
        val v0 = cube.v.toDouble()
        val v1 = v0 + d
        val v2 = v1 + h
        
        fun quad(a: Vector3d, b: Vector3d, c: Vector3d, e: Vector3d, pu0: Double, pv0: Double, pu1: Double, pv1: Double) =
            listOf(Vertex(a, pu1, pv0), Vertex(b, pu0, pv0), Vertex(c, pu0, pv1), Vertex(e, pu1, pv1))
        
        return listOf(
            quad(l1, l0, t0, t1, u1, v0, u2, v1),
            quad(t2, t3, l3, l2, u2, v1, u22, v0),
            quad(t0, l0, l3, t3, u0, v1, u1, v2),
            quad(t1, t0, t3, t2, u1, v1, u2, v2),
            quad(l1, t1, t2, l2, u2, v1, u3, v2),
            quad(l0, l1, l2, l3, u3, v1, u4, v2)
        )
    }
    
    private fun classifyFace(poly: List<Vertex>, from: DoubleArray, to: DoubleArray): Model.Direction {
        for (dir in Model.Direction.entries) {
            val [axisIdx, positive] = when (dir) {
                Model.Direction.WEST -> 0 to false
                Model.Direction.EAST -> 0 to true
                Model.Direction.DOWN -> 1 to false
                Model.Direction.UP -> 1 to true
                Model.Direction.NORTH -> 2 to false
                Model.Direction.SOUTH -> 2 to true
            }
            val plane = if (positive) to[axisIdx] else from[axisIdx]
            if (poly.all { abs(axisVal(it.pos, axisIdx) - plane) < 1e-5 }) {
                return dir
            }
        }
        error("Boat polygon did not align with any cube face")
    }
    
    private fun solveFaceUv(
        dir: Model.Direction,
        poly: List<Vertex>,
        from: DoubleArray,
        to: DoubleArray
    ): Pair<Vector4d, Int> {
        val corners = FACE_CORNERS.getValue(dir)
        val wanted = corners.map { pick ->
            val target = Vector3d(
                if (pick[0]) to[0] else from[0],
                if (pick[1]) to[1] else from[1],
                if (pick[2]) to[2] else from[2]
            )
            poly.minBy { it.pos.distanceSquared(target) }
        }
        for (shift in 0..3) {
            val mapped = arrayOfNulls<Vertex>(4)
            for (i in 0..3) mapped[(i + shift) % 4] = wanted[i]
            val minU = mapped[0]!!.u; val minV = mapped[0]!!.v
            val maxU = mapped[2]!!.u; val maxV = mapped[2]!!.v
            if (same(mapped[1]!!.u, minU) && same(mapped[1]!!.v, maxV) &&
                same(mapped[3]!!.u, maxU) && same(mapped[3]!!.v, minV)
            ) {
                return Vector4d(snap(minU), snap(minV), snap(maxU), snap(maxV)) to (shift * 90)
            }
        }
        error("Could not solve rectangular UV for boat face $dir")
    }
    
    private fun axisVal(v: Vector3d, axis: Int): Double = when (axis) {
        0 -> v.x
        1 -> v.y
        else -> v.z
    }
    
    private fun snap(d: Double): Double = round(d * 1e4) / 1e4
    private fun same(a: Double, b: Double): Boolean = abs(a - b) < 1e-6
    
    private fun clampedLerp(factor: Float, min: Float, max: Float): Float = when {
        factor <= 0f -> min
        factor >= 1f -> max
        else -> min + factor * (max - min)
    }
    
    private fun sinMth(v: Float): Float =
        SIN_TABLE[((v.toDouble() * 10430.378350470453).toLong() and 65535L).toInt()]
    
}
