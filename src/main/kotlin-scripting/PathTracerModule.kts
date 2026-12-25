import com.darkorbit.POIType
import com.github.m9w.config.config
import com.github.m9w.context.context
import com.github.m9w.game.Point
import com.github.m9w.game.PositionImpl.Companion.distanceTo
import com.github.m9w.game.entities.PoiImpl
import com.github.m9w.metaplugins.EntitiesModule
import com.github.m9w.metaplugins.MapModule
import com.github.m9w.metaplugins.PathTracer
import java.util.ArrayList
import java.util.HashSet
import java.util.LinkedList
import kotlin.math.cos
import kotlin.math.sin

class PathTracerModule : PathTracer {
    private val entities: EntitiesModule by context
    private val mapModule: MapModule by context
    private var points: MutableSet<Location> = HashSet()
    private var areas: List<PoiImpl> = ArrayList()
    private var changed = true
    private val closedList: MutableSet<Location?> = HashSet()
    private val openList: MutableSet<Location> = HashSet<Location>()
    private val fragmentedPath: MutableList<Location> = ArrayList<Location>()
    private val moveInMapRange: Boolean by config(true)

    override fun onChange() {
        changed = true
    }

    override fun traceTo(destination: Point): List<Point> {
        val current = entities.hero.position.loc
        if (changed) {
            areas = entities.get<PoiImpl>().filter { it.type == POIType.NO_ACCESS }
            points = areas.flatMap { it.getPoints().map { it.loc } }.filter { !isOutOfMap(it) && canMove(it) }.toMutableSet()
            points.forEach { it.fillLineOfSight(this) }
            changed = false
        }
        val fixedCurrent = fixToClosest(current)
        val fixedDestination = fixToClosest(destination.loc)
        val list = LinkedList<Location>()
        if (hasLineOfSight(fixedCurrent, fixedDestination)
            || !calculate(this, fixedCurrent, fixedDestination, list)
        ) list.add(fixedDestination)
        if (current.distanceTo(fixedCurrent) > 50) list.addFirst(fixedCurrent)
        return list.map { it.point }
    }

    private fun calculate(finder: PathTracerModule, from: Location, to: Location, path: LinkedList<Location>): Boolean {
        val isFromNew = finder.insertLocationImpl(from)
        val isToNew = finder.insertLocationImpl(to)
        val foundPath = build(from, to)
        if (foundPath) unfragment(from, to, path)
        if (isFromNew) finder.removeLocationImpl(from)
        if (isToNew) finder.removeLocationImpl(to)
        return foundPath
    }

    private fun fixToClosest(initial: Location): Location {
        var result = initial
        var area = areaTo(result)
        if (area != null) {
            result = area.toSide(result.point).loc
            area = areaTo(result)
        }
        if (isOutOfMap(result)) {
            if (moveInMapRange)
                result = Location(result.x.coerceIn(0, mapModule.map.width), result.y.coerceIn(0, mapModule.map.height))
            if (canMove(result)) return result
        } else if (area == null) return result

        var angle = 0.0
        var distance = 0.0
        while (distance < 20000) {
            result = Location(initial.x - (cos(angle) * distance).toInt(), initial.y - (sin(angle) * distance).toInt())
            angle += 0.306
            distance += 5.0

            if (!isOutOfMap(result) && (area == null || !area.containsPoint(result.point)) && (areaTo(result).also { area = it }) == null)
                return result
        }

        if (distance >= 20000) {
            val closest: Location? = closest(initial)
            if (closest != null) return closest
        }
        return initial
    }

    private fun insertLocationImpl(point: Location): Boolean {
        if (points.contains(point)) return false
        points.add(point)
        point.fillLineOfSight(this)
        for (other in point.lineOfSight) other.lineOfSight.add(point)
        return true
    }

    private fun removeLocationImpl(point: Location) {
        if (!points.remove(point)) return
        for (other in point.lineOfSight) other.lineOfSight.remove(point)
    }

    private fun closest(point: Location): Location? = points.minByOrNull { it.distanceTo(point) }

    private fun isOutOfMap(point: Location): Boolean = mapModule.map.isOutOfMap(point.x, point.y)

    private fun canMove(point: Location): Boolean = areas.none { it.containsPoint(point.point) }

    private fun areaTo(point: Location): PoiImpl? = areas.find { it.containsPoint(point.point) }

    private fun hasLineOfSight(point1: Location, point2: Location): Boolean = areas.none { it.intersectsLine(point1.point, point2.point) }

    private fun build(from: Location, to: Location): Boolean {
        closedList.clear()
        openList.clear()
        fragmentedPath.clear()
        from.set(from.distanceTo(to).toInt(), 0, 0)
        openList.add(from)
        fragmentedPath.add(from)

        var current: Location? = from
        while (current != to && openList.isNotEmpty()) {
            openList.remove(current)
            closedList.add(current)
            current?.let {
                it.lineOfSight.forEach { neighbor ->
                    if (closedList.contains(neighbor)) return@forEach
                    val g = it.g + it.distanceTo(neighbor).toInt()
                    if (!openList.add(neighbor) && g >= neighbor.g) return@forEach
                    neighbor.set(g + to.distanceTo(neighbor).toInt(), g,current.s + 1)
                    fragmentedPath.add(neighbor)
                }
            }
            current = openList.minByOrNull { it.f }
        }
        return current == to
    }

    private fun unfragment(from: Location?, to: Location, target: LinkedList<Location>) {
        var current = to
        while (current != from) {
            target.addFirst(current)
            current = fragmentedPath.filter { current.lineOfSight.contains(it) && current.s == it.s + 1 }
                .minBy { it.g + it.distanceTo(current) }
        }
    }

    private class Location(val x: Int, val y: Int) {
        val point = x to y
        var f: Int = 0
        var g: Int = 0
        var s: Int = 0
        var lineOfSight: MutableSet<Location> = HashSet()

        override fun hashCode(): Int = 32 * x + y

        override fun toString(): String = "Location($x, $y)"

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Location) return false
            return !(x != other.x || y != other.y)
        }

        fun set(f: Int, g: Int, s: Int) {
            this.f = f
            this.g = g
            this.s = s
        }

        fun fillLineOfSight(finder: PathTracerModule) {
            lineOfSight.clear()
            finder.points.filter { it !== this && finder.hasLineOfSight(it, this) }.forEach { lineOfSight.add(it) }
        }

        fun distanceTo(other: Location): Double = this.point.distanceTo(other.point)
    }

    private val Point.loc get() = Location(first, second)
}
/** @m9w/darkorbit-cli-client
 * eWekki0dQqpVg/e68HNMBk7PRA81ehPRh9rZ+pNnJUFRbGCi3xvrs03MXeOfYtVmZ+dmcaKVRvPiUAaHWKeid2UBr79U1AIVYQSk
 * qwBW3lscgQgnUrQt5XfiaM5B486IXMfysbkb1T6l8+9MsH9jDbiex5ox9a1ILbg6iaEOWL0pZAsznqMitXU4/adSWkvJPCyQzHiM
 * +nqbNxiaVc/5FT6XSOcCLtPoS+YmVnywObr+t5w0bte7APg5F+dWDF/pIImkWm/o4VGTdcECIaePfpg0IIoeMzVuc5YBFxNp5h/C
 * rQVOeaPH4+o+ms/R5hb8VGjHkywcr8kcqlx1PzylHxP3NKMWbUt6yNavr6DRnw2ip/KZDzBG9C3gMNmHRCw/4FbwQNnNStK1ymlq
 * /Ut0da01Mls9Wn9E8n/zhhwK7Ljw+O9TzB8Ujx8ANV0slQS70aTfH+gmxIN3wKW6KO9ZyO3wj6agpI7FXTIcXg+wNudnvGQ6Qk4j
 * ypmAS2n45Z3GhNImmSBP2EhJ46/d10leNRsOlklWK+ufWA83LVa0Vh5sQse5F4zkV9RBtq2d9nq1vSxFk2vtZNNgspeejmXhnrx8
 * 0I7LomJ5dFMWRuzZNNw7qOLCX2TxqZ6f1oF625cerjlqy5efQCfDp/u29KnxmpszD+z1rOmmqVjrrMnsFKU=
 * */