package org.openstreetmap.josm.plugins.buildingalignment;

import static org.openstreetmap.josm.tools.I18n.tr;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

import org.openstreetmap.josm.command.Command;
import org.openstreetmap.josm.command.MoveCommand;
import org.openstreetmap.josm.command.SequenceCommand;
import org.openstreetmap.josm.data.coor.EastNorth;
import org.openstreetmap.josm.data.osm.DataSet;
import org.openstreetmap.josm.data.osm.Node;
import org.openstreetmap.josm.data.osm.OsmPrimitive;
import org.openstreetmap.josm.data.osm.Relation;
import org.openstreetmap.josm.data.osm.Way;
import org.openstreetmap.josm.data.projection.Projection;
import org.openstreetmap.josm.tools.Geometry;

final class BuildingAlignment {
    private static final double RIGHT_ANGLE = Math.PI / 2;
    private static final double MIN_WALL_AGREEMENT = 0.75;
    private static final double ANGLE_EPSILON = 1e-7;

    private BuildingAlignment() {
    }

    static boolean isBuilding(OsmPrimitive primitive) {
        return primitive instanceof Way way && way.isUsable() && way.isClosed()
                && way.hasKey("building") && !way.hasTag("building", "no");
    }

    static Result plan(DataSet dataSet, Projection projection) {
        var selection = dataSet.getSelectedWays().stream().filter(BuildingAlignment::isBuilding).toList();
        var buildings = selection.stream().map(way -> readOutline(way, projection)).filter(Objects::nonNull).toList();
        int skipped = selection.size() - buildings.size();
        if (buildings.size() < 2) {
            return new Result(null, buildings.size(), skipped);
        }

        var reference = buildings.stream().max(Comparator.comparingDouble(Outline::longestWall)
                .thenComparingLong(outline -> outline.way().getUniqueId())).orElseThrow();
        var moves = new ArrayList<Command>();
        for (var outline : buildings) {
            double angle = Math.IEEEremainder(reference.orientation() - outline.orientation(), RIGHT_ANGLE);
            if (Math.abs(angle) <= ANGLE_EPSILON) {
                continue;
            }
            var targets = outline.points().stream().map(point -> point.rotate(outline.center(), -angle)).toList();
            if (targets.stream().map(projection::eastNorth2latlon)
                    .anyMatch(coordinate -> !projection.getWorldBoundsLatLon().contains(coordinate))) {
                skipped++;
                continue;
            }
            for (int i = 0; i < targets.size(); i++) {
                EastNorth from = outline.points().get(i);
                EastNorth to = targets.get(i);
                moves.add(new MoveCommand(dataSet, outline.nodes().get(i), from, to));
            }
        }
        var command = moves.isEmpty() ? null : new SequenceCommand(dataSet, tr("Align Selected Buildings"), moves, false);
        return new Result(command, buildings.size(), skipped);
    }

    private static Outline readOutline(Way way, Projection projection) {
        if (way.getReferrers().stream().anyMatch(referrer -> referrer instanceof Relation relation
                && relation.hasTag("type", "multipolygon"))) {
            return null;
        }
        var nodes = way.getNodes().subList(0, way.getNodesCount() - 1);
        if (nodes.size() < 3 || new HashSet<>(nodes).size() != nodes.size()
                || nodes.stream().anyMatch(node -> !node.isUsable()
                || node.getReferrers().stream().anyMatch(referrer -> referrer != way))) {
            return null;
        }
        var points = nodes.stream().map(node -> node.getEastNorth(projection)).toList();
        if (points.stream().anyMatch(point -> point == null || !point.isValid()) || Geometry.getArea(way.getNodes()).isEmpty()) {
            return null;
        }

        double totalWallLength = 0;
        double longestWall = 0;
        double referenceWallHeading = 0;
        double axisX = 0;
        double axisY = 0;
        for (int i = 0; i < points.size(); i++) {
            var start = points.get(i);
            var end = points.get((i + 1) % points.size());
            double dx = end.east() - start.east();
            double dy = end.north() - start.north();
            double length = Math.hypot(dx, dy);
            double heading = Math.atan2(dy, dx);
            // Opposite and perpendicular walls vote for the same pair of axes.
            axisX += length * Math.cos(4 * heading);
            axisY += length * Math.sin(4 * heading);
            totalWallLength += length;
            if (length > longestWall) {
                longestWall = length;
                referenceWallHeading = heading;
            }
        }
        double dominantAxis = Math.atan2(axisY, axisX) / 4;
        if (Math.hypot(axisX, axisY) < MIN_WALL_AGREEMENT * totalWallLength
                || Math.abs(Math.IEEEremainder(referenceWallHeading - dominantAxis, RIGHT_ANGLE)) > RIGHT_ANGLE / 4) {
            return null;
        }
        return new Outline(way, nodes, points, Geometry.getCentroidEN(points), referenceWallHeading, longestWall);
    }

    record Result(SequenceCommand command, int eligible, int skipped) {
    }

    private record Outline(Way way, List<Node> nodes, List<EastNorth> points, EastNorth center, double orientation,
            double longestWall) {
    }
}
