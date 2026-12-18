package org.openstreetmap.josm.plugins.buildingalignment;

import java.awt.geom.Line2D;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import org.openstreetmap.josm.command.AddCommand;
import org.openstreetmap.josm.command.ChangeNodesCommand;
import org.openstreetmap.josm.command.Command;
import org.openstreetmap.josm.command.DeleteCommand;
import org.openstreetmap.josm.command.MoveCommand;
import org.openstreetmap.josm.command.SequenceCommand;
import org.openstreetmap.josm.data.coor.EastNorth;
import org.openstreetmap.josm.data.osm.DataSet;
import org.openstreetmap.josm.data.osm.Node;
import org.openstreetmap.josm.data.osm.Relation;
import org.openstreetmap.josm.data.osm.Way;
import org.openstreetmap.josm.data.projection.Projection;

final class FillBuildingCorner {
    private static final double RIGHT_ANGLE = Math.PI / 2;
    private static final double ANGLE_TOLERANCE = Math.toRadians(5);
    private static final double STRAIGHT_TOLERANCE = Math.toRadians(0.5);
    private static final double COORDINATE_EPSILON = 1e-6;

    private FillBuildingCorner() { }

    static String name() {
        return BuildingAlignmentPlugin.text("Fill L-Shaped Building Corners", "ㄱ자 건물을 직사각형으로 채우기");
    }

    static Result plan(DataSet dataSet, Projection projection) {
        var ways = dataSet.getSelectedWays().stream().filter(BuildingAlignment::isBuilding).toList();
        var commands = new ArrayList<Command>();
        int filled = 0;
        for (var way : ways) {
            var changes = fill(dataSet, way, projection);
            if (!changes.isEmpty()) {
                commands.addAll(changes);
                filled++;
            }
        }
        var command = commands.isEmpty() ? null : new SequenceCommand(dataSet, name(), commands, false);
        return new Result(command, ways.size() - filled);
    }

    private static List<Command> fill(DataSet dataSet, Way way, Projection projection) {
        if (way.getReferrers().stream().anyMatch(referrer -> referrer instanceof Relation relation && relation.isMultipolygon())) {
            return List.of();
        }
        var nodes = way.getNodes().subList(0, way.getNodesCount() - 1);
        if (nodes.size() < 6 || new HashSet<>(nodes).size() != nodes.size() || nodes.stream().anyMatch(node -> !node.isUsable())) {
            return List.of();
        }
        var points = nodes.stream().map(node -> node.getEastNorth(projection)).toList();
        if (points.stream().anyMatch(point -> point == null || !point.isValid()) || new HashSet<>(points).size() != points.size()) {
            return List.of();
        }
        var vertices = new ArrayList<Vertex>();
        for (int i = 0; i < points.size(); i++) {
            if (Math.abs(turn(points, i)) > STRAIGHT_TOLERANCE) {
                vertices.add(new Vertex(nodes.get(i), points.get(i)));
            }
        }
        if (vertices.size() != 6) return List.of();
        var corners = vertices.stream().map(Vertex::point).toList();
        int inner = insideCorner(corners);
        if (inner < 0 || !isSimple(points)) return List.of();

        // The three corners outside the notch are consecutive in either winding order.
        var kept = List.of(vertices.get((inner + 2) % 6), vertices.get((inner + 3) % 6), vertices.get((inner + 4) % 6));
        var targets = rectangle(points, kept);
        if (targets.isEmpty()) return List.of();
        var coordinates = targets.stream().map(projection::eastNorth2latlon).toList();
        if (coordinates.stream().anyMatch(coordinate -> !projection.getWorldBoundsLatLon().contains(coordinate))) return List.of();

        var keptNodes = kept.stream().map(Vertex::node).toList();
        var discarded = nodes.stream().filter(node -> !keptNodes.contains(node)).toList();
        if (discarded.stream().anyMatch(node -> !canChange(node, way))) return List.of();
        var commands = new ArrayList<Command>();
        for (int i = 0; i < kept.size(); i++) {
            var vertex = kept.get(i);
            if (vertex.point().distance(targets.get(i)) > COORDINATE_EPSILON) {
                if (!canChange(vertex.node(), way)) return List.of();
                commands.add(new MoveCommand(dataSet, vertex.node(), vertex.point(), targets.get(i)));
            }
        }
        var added = new Node(coordinates.get(3));
        var rectangleNodes = List.of(keptNodes.get(0), keptNodes.get(1), keptNodes.get(2), added, keptNodes.get(0));
        commands.add(new AddCommand(dataSet, added));
        commands.add(new ChangeNodesCommand(dataSet, way, rectangleNodes));
        commands.add(new DeleteCommand(dataSet, discarded));
        return commands;
    }

    private static boolean canChange(Node node, Way way) {
        return !node.hasKeys() && node.getReferrers().stream().allMatch(referrer -> referrer == way);
    }

    private static double turn(List<EastNorth> points, int index) {
        var before = points.get(index).subtract(points.get((index + points.size() - 1) % points.size()));
        var after = points.get((index + 1) % points.size()).subtract(points.get(index));
        return Math.atan2(before.east() * after.north() - before.north() * after.east(), dot(before, after));
    }

    private static int insideCorner(List<EastNorth> corners) {
        int left = 0;
        int leftIndex = -1;
        int rightIndex = -1;
        for (int i = 0; i < corners.size(); i++) {
            double angle = turn(corners, i);
            if (Math.abs(Math.abs(angle) - RIGHT_ANGLE) > ANGLE_TOLERANCE) return -1;
            if (angle > 0) {
                left++;
                leftIndex = i;
            } else {
                rightIndex = i;
            }
        }
        if (left == 1) return leftIndex;
        return left == corners.size() - 1 ? rightIndex : -1;
    }

    private static boolean isSimple(List<EastNorth> points) {
        int size = points.size();
        for (int i = 0; i < size; i++) {
            var a = points.get(i);
            var b = points.get((i + 1) % size);
            for (int j = i + 2; j < size; j++) {
                if (i == 0 && j == size - 1) continue;
                var c = points.get(j);
                var d = points.get((j + 1) % size);
                if (Line2D.linesIntersect(a.east(), a.north(), b.east(), b.north(), c.east(), c.north(), d.east(), d.north())) {
                    return false;
                }
            }
        }
        return true;
    }

    private static List<EastNorth> rectangle(List<EastNorth> points, List<Vertex> kept) {
        var origin = kept.get(1).point();
        var firstWall = origin.subtract(kept.get(0).point());
        var secondWall = kept.get(2).point().subtract(origin);
        // Orient the rectangle by the longer of the two uninterrupted outer walls.
        var wall = firstWall.length() >= secondWall.length() ? firstWall : secondWall;
        var xAxis = wall.scale(1 / wall.length());
        var yAxis = new EastNorth(-xAxis.north(), xAxis.east());
        var local = points.stream().map(point -> point.subtract(origin)).toList();
        double minX = local.stream().mapToDouble(point -> dot(point, xAxis)).min().orElseThrow();
        double maxX = local.stream().mapToDouble(point -> dot(point, xAxis)).max().orElseThrow();
        double minY = local.stream().mapToDouble(point -> dot(point, yAxis)).min().orElseThrow();
        double maxY = local.stream().mapToDouble(point -> dot(point, yAxis)).max().orElseThrow();
        if (maxX - minX <= COORDINATE_EPSILON || maxY - minY <= COORDINATE_EPSILON) return List.of();

        var order = kept.stream().map(Vertex::point).map(point -> point.subtract(origin))
                .map(point -> (dot(point, xAxis) > (minX + maxX) / 2 ? 1 : 0)
                        | (dot(point, yAxis) > (minY + maxY) / 2 ? 2 : 0)).toList();
        int first = order.get(0);
        int second = order.get(1);
        int third = order.get(2);
        if (first == third || Integer.bitCount(first ^ second) != 1 || Integer.bitCount(second ^ third) != 1) return List.of();
        int missing = first ^ second ^ third;
        return List.of(first, second, third, missing).stream()
                .map(corner -> origin.add(xAxis.scale((corner & 1) == 0 ? minX : maxX))
                        .add(yAxis.scale((corner & 2) == 0 ? minY : maxY))).toList();
    }

    private static double dot(EastNorth first, EastNorth second) {
        return first.east() * second.east() + first.north() * second.north();
    }

    record Result(SequenceCommand command, int skipped) { }

    private record Vertex(Node node, EastNorth point) { }
}
