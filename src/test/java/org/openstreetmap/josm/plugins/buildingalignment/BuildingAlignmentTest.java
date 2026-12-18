package org.openstreetmap.josm.plugins.buildingalignment;

import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.swing.KeyStroke;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import org.openstreetmap.josm.data.UndoRedoHandler;
import org.openstreetmap.josm.data.coor.EastNorth;
import org.openstreetmap.josm.data.osm.DataSet;
import org.openstreetmap.josm.data.osm.Node;
import org.openstreetmap.josm.data.osm.Way;
import org.openstreetmap.josm.data.preferences.JosmBaseDirectories;
import org.openstreetmap.josm.data.preferences.JosmUrls;
import org.openstreetmap.josm.data.projection.Projection;
import org.openstreetmap.josm.data.projection.ProjectionRegistry;
import org.openstreetmap.josm.data.projection.Projections;
import org.openstreetmap.josm.gui.MainApplication;
import org.openstreetmap.josm.gui.layer.OsmDataLayer;
import org.openstreetmap.josm.plugins.PluginInformation;
import org.openstreetmap.josm.spi.preferences.Config;
import org.openstreetmap.josm.spi.preferences.MemoryPreferences;
import org.openstreetmap.josm.tools.Geometry;

public final class BuildingAlignmentTest {
    private static final double EPSILON = 1e-6;

    private BuildingAlignmentTest() {
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("josm.home", Files.createTempDirectory("josm-alignment-test-").toString());
        Config.setPreferencesInstance(new MemoryPreferences());
        Config.setBaseDirectoriesProvider(JosmBaseDirectories.getInstance());
        Config.setUrlsProvider(JosmUrls.getInstance());
        var projection = Projections.getProjectionByCode("EPSG:3857");
        ProjectionRegistry.setProjection(projection);
        var plugin = new PluginInformation(new File(args[0]));
        check(plugin.className.equals(BuildingAlignmentPlugin.class.getName()), "Wrong manifest entry point");
        check(plugin.mainversion == 19678, "Wrong JOSM target revision");
        SwingUtilities.invokeAndWait(() -> testAlignment(projection));
        System.out.println("PASS plugin manifest, multi-building alignment, outline preservation, shared nodes, undo and redo");
        SwingUtilities.invokeAndWait(() -> testFillCorner(projection));
        System.out.println("PASS filling rotated L-shaped buildings in either order, preserving protected nodes, undo and redo");
        var content = MainApplication.class.getDeclaredField("contentPanePrivate");
        content.setAccessible(true);
        content.set(null, new JPanel());
        SwingUtilities.invokeAndWait(() -> testFillShortcut(projection));
        System.out.println("PASS registered shortcut fills a building on the active edit layer");
    }

    private static void testFillShortcut(Projection projection) {
        var dataSet = new DataSet();
        var way = building(dataSet, projection, new EastNorth(14_000_000, 4_000_000), 0,
                List.of(new EastNorth(0, 0), new EastNorth(10, 0), new EastNorth(10, 4),
                        new EastNorth(4, 4), new EastNorth(4, 9), new EastNorth(0, 9)));
        var edit = new OsmDataLayer(dataSet, "Fill shortcut fixture", null);
        var manager = MainApplication.getLayerManager();
        manager.addLayer(edit, false);
        var action = new FillBuildingCornerAction();
        try {
            manager.setActiveLayer(edit);
            dataSet.setSelected(way);
            var shortcut = action.getShortcut();
            var expected = KeyStroke.getKeyStroke(KeyEvent.VK_R,
                    InputEvent.CTRL_DOWN_MASK | InputEvent.ALT_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK);
            check(shortcut.getKeyStroke().equals(expected), "The default shortcut differs from the documented key");
            var registered = MainApplication.getRegisteredActionShortcut(shortcut);
            check(registered == action && action.isEnabled(), "The action was not registered for the selected building");
            registered.actionPerformed(new ActionEvent(edit, ActionEvent.ACTION_PERFORMED, "fill-corner"));
            check(way.isClosed() && way.getNodesCount() == 5, "The registered shortcut did not fill the building");
        } finally {
            action.destroy();
            manager.removeLayer(edit);
        }
    }

    private static void testFillCorner(Projection projection) {
        var dataSet = new DataSet();
        var lShape = List.of(new EastNorth(0, 0), new EastNorth(5, 0), new EastNorth(10, 0), new EastNorth(10, 4),
                new EastNorth(4, 4), new EastNorth(4, 9), new EastNorth(0, 9));
        var first = building(dataSet, projection, new EastNorth(14_000_000, 4_000_000), 37, lShape);
        first.put("addr:housenumber", "21");
        var reversed = new ArrayList<>(lShape);
        Collections.reverse(reversed);
        var second = building(dataSet, projection, new EastNorth(14_000_050, 4_000_000), -26, reversed);
        var protectedBuilding = building(dataSet, projection, new EastNorth(14_000_100, 4_000_000), 12, lShape);
        protectedBuilding.getNode(4).put("entrance", "yes");
        var sharedBuilding = building(dataSet, projection, new EastNorth(14_000_150, 4_000_000), 12, lShape);
        var other = new Way();
        other.setNodes(List.of(sharedBuilding.getNode(3), sharedBuilding.getNode(4)));
        dataSet.addPrimitive(other);
        var rectangle = rectangle(dataSet, projection, new EastNorth(14_000_200, 4_000_000), 10, 9, 37);
        var uShape = building(dataSet, projection, new EastNorth(14_000_250, 4_000_000), 37,
                List.of(new EastNorth(0, 0), new EastNorth(10, 0), new EastNorth(10, 9), new EastNorth(7, 9),
                        new EastNorth(7, 4), new EastNorth(3, 4), new EastNorth(3, 9), new EastNorth(0, 9)));
        var skewed = building(dataSet, projection, new EastNorth(14_000_300, 4_000_000), 37,
                List.of(new EastNorth(0, 0), new EastNorth(10, 0), new EastNorth(12, 4),
                        new EastNorth(4, 4), new EastNorth(4, 9), new EastNorth(0, 9)));
        var skipped = List.of(protectedBuilding, sharedBuilding, rectangle, uShape, skewed);
        var originals = List.of(first.getNodes(), second.getNodes());
        var unchanged = skipped.stream().map(Way::getNodes).toList();
        dataSet.setSelected(first, second, protectedBuilding, sharedBuilding, rectangle, uShape, skewed);

        var fill = FillBuildingCorner.plan(dataSet, projection);
        check(fill.command() != null && fill.skipped() == skipped.size(), "Only the two eligible L outlines should change");
        var history = UndoRedoHandler.getInstance();
        history.add(fill.command());

        for (var way : List.of(first, second)) {
            check(way.isClosed() && way.getNodesCount() == 5, "The filled way is not a four-corner ring");
            var points = points(way, projection);
            for (int i = 0; i < 4; i++) {
                var before = points.get(i).subtract(points.get((i + 3) % 4));
                var after = points.get((i + 1) % 4).subtract(points.get(i));
                check(Math.abs(before.east() * after.east() + before.north() * after.north()) < EPSILON,
                        "A rectangle corner is not perpendicular");
                check(Math.abs(before.length() - 9) < EPSILON || Math.abs(before.length() - 10) < EPSILON,
                        "Outer width or height changed");
            }
        }
        check(first.hasTag("addr:housenumber", "21"), "The original way lost its tags");
        check(first.getNodes().containsAll(List.of(originals.get(0).get(0), originals.get(0).get(2), originals.get(0).get(6))),
                "Outer corner nodes were replaced");
        check(originals.get(0).get(4).isDeleted(), "The old inside corner was left as an orphan");
        check(skipped.stream().map(Way::getNodes).toList().equals(unchanged), "An ineligible way was modified");
        check(FillBuildingCorner.plan(dataSet, projection).command() == null, "Filling is not idempotent");

        history.undo();
        check(List.of(first.getNodes(), second.getNodes()).equals(originals) && !originals.get(0).get(4).isDeleted(),
                "Undo lost the original ways or inside corner");
        history.redo();
        check(first.getNodesCount() == 5 && second.getNodesCount() == 5, "Redo did not fill both buildings");
    }

    private static void testAlignment(Projection projection) {
        var dataSet = new DataSet();
        var reference = rectangle(dataSet, projection, new EastNorth(14_000_000, 4_000_000), 30, 12, 43);
        var nearQuarterTurn = rectangle(dataSet, projection, new EastNorth(14_000_050, 4_000_000), 18, 8, -43);
        var skewed = building(dataSet, projection, new EastNorth(14_000_100, 4_000_000), 30,
                List.of(new EastNorth(-7, -4), new EastNorth(7, -4), new EastNorth(7, 4), new EastNorth(-6, 4)));
        var shared = rectangle(dataSet, projection, new EastNorth(14_000_150, 4_000_000), 14, 7, 35);
        var otherWay = new Way();
        otherWay.setNodes(List.of(shared.firstNode(), shared.getNode(1)));
        dataSet.addPrimitive(otherWay);
        dataSet.setSelected(reference, nearQuarterTurn, skewed, shared);

        var originals = List.of(points(reference, projection), points(nearQuarterTurn, projection),
                points(skewed, projection), points(shared, projection));
        var alignment = BuildingAlignment.plan(dataSet, projection);
        check(alignment.eligible() == 3 && alignment.skipped() == 1, "Shared building was not excluded");
        check(alignment.command() != null, "No alignment command was produced");
        var history = UndoRedoHandler.getInstance();
        history.add(alignment.command());

        var rotated = points(nearQuarterTurn, projection);
        var rotatedSkewed = points(skewed, projection);
        check(points(reference, projection).equals(originals.get(0)), "The reference moved");
        check(points(shared, projection).equals(originals.get(3)), "Shared nodes moved");
        double heading = heading(rotated);
        check(Math.abs(Math.toDegrees(heading) + 47) < EPSILON, "Rotation was not the shortest turn");
        check(Math.abs(Math.IEEEremainder(heading - heading(originals.get(0)), Math.PI / 2)) < EPSILON,
                "Buildings do not share their axes");
        check(Math.abs(Math.IEEEremainder(heading(rotatedSkewed) - heading, Math.PI / 2)) < EPSILON,
                "The longest walls do not align on a slightly skewed building");
        checkRigid(originals.get(1), rotated);
        checkRigid(originals.get(2), rotatedSkewed);
        check(BuildingAlignment.plan(dataSet, projection).command() == null, "Alignment is not idempotent");

        history.undo();
        checkClose(points(nearQuarterTurn, projection), originals.get(1), "Undo lost original vertices");
        checkClose(points(skewed, projection), originals.get(2), "Undo lost skewed building vertices");
        history.redo();
        checkClose(points(nearQuarterTurn, projection), rotated, "Redo failed");
        checkClose(points(skewed, projection), rotatedSkewed, "Redo lost skewed building vertices");
    }

    private static Way rectangle(DataSet dataSet, Projection projection, EastNorth center, double width,
            double height, double degrees) {
        return building(dataSet, projection, center, degrees, List.of(new EastNorth(-width / 2, -height / 2),
                new EastNorth(width / 2, -height / 2), new EastNorth(width / 2, height / 2),
                new EastNorth(-width / 2, height / 2)));
    }

    private static Way building(DataSet dataSet, Projection projection, EastNorth center, double degrees,
            List<EastNorth> offsets) {
        var nodes = new ArrayList<Node>();
        for (var offset : offsets) {
            var position = center.add(offset.rotate(EastNorth.ZERO, -Math.toRadians(degrees)));
            var node = new Node(projection.eastNorth2latlon(position));
            dataSet.addPrimitive(node);
            nodes.add(node);
        }
        nodes.add(nodes.get(0));
        var way = new Way();
        way.setNodes(nodes);
        way.put("building", "yes");
        dataSet.addPrimitive(way);
        return way;
    }

    private static List<EastNorth> points(Way way, Projection projection) {
        return way.getNodes().subList(0, way.getNodesCount() - 1).stream()
                .map(node -> node.getEastNorth(projection)).toList();
    }

    private static double heading(List<EastNorth> points) {
        return Math.atan2(points.get(1).north() - points.get(0).north(), points.get(1).east() - points.get(0).east());
    }

    private static void checkRigid(List<EastNorth> before, List<EastNorth> after) {
        check(Geometry.getCentroidEN(before).distance(Geometry.getCentroidEN(after)) < EPSILON, "Center moved");
        for (int i = 0; i < before.size(); i++) {
            for (int j = i + 1; j < before.size(); j++) {
                double distanceChange = before.get(i).distance(before.get(j)) - after.get(i).distance(after.get(j));
                check(Math.abs(distanceChange) < EPSILON, "Outline changed shape");
            }
        }
    }

    private static void checkClose(List<EastNorth> actual, List<EastNorth> expected, String message) {
        for (int i = 0; i < expected.size(); i++) {
            check(actual.get(i).distance(expected.get(i)) < EPSILON, message);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
