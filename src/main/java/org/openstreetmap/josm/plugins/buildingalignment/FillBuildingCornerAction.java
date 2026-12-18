package org.openstreetmap.josm.plugins.buildingalignment;

import static org.openstreetmap.josm.plugins.buildingalignment.BuildingAlignmentPlugin.text;
import static org.openstreetmap.josm.tools.I18n.tr;

import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.Collection;
import java.util.List;

import org.openstreetmap.josm.actions.JosmAction;
import org.openstreetmap.josm.data.UndoRedoHandler;
import org.openstreetmap.josm.data.osm.OsmPrimitive;
import org.openstreetmap.josm.data.projection.ProjectionRegistry;
import org.openstreetmap.josm.gui.Notification;
import org.openstreetmap.josm.tools.Shortcut;

final class FillBuildingCornerAction extends JosmAction {
    private static final long serialVersionUID = 1L;

    FillBuildingCornerAction() {
        super(FillBuildingCorner.name(), null,
                text("Fill the missing corner of each selected L-shaped building", "선택한 ㄱ자 건물의 빈 모서리를 채웁니다"),
                Shortcut.registerShortcut("buildingalignment:fill-corner", tr("Tools: {0}", FillBuildingCorner.name()),
                        KeyEvent.VK_R, Shortcut.ALT_CTRL_SHIFT), false);
    }

    @Override
    protected void updateEnabledState() {
        var dataSet = getLayerManager().getEditDataSet();
        updateEnabledState(dataSet == null ? List.of() : dataSet.getSelected());
    }

    @Override
    protected void updateEnabledState(Collection<? extends OsmPrimitive> selection) {
        var dataSet = getLayerManager().getEditDataSet();
        setEnabled(dataSet != null && !dataSet.isLocked() && selection != null
                && selection.stream().anyMatch(BuildingAlignment::isBuilding));
    }

    @Override
    public void actionPerformed(ActionEvent event) {
        var dataSet = getLayerManager().getEditDataSet();
        if (!isEnabled() || dataSet == null || dataSet.isLocked()) return;
        var result = FillBuildingCorner.plan(dataSet, ProjectionRegistry.getProjection());
        if (result.command() == null) {
            new Notification(text("Select an L-shaped building with one right-angled notch that can be edited independently.",
                    "직각으로 파인 모서리가 하나 있고 독립적으로 수정할 수 있는 ㄱ자 건물을 선택하세요.")).show();
        } else {
            UndoRedoHandler.getInstance().add(result.command());
            if (result.skipped() > 0) {
                new Notification(text("Some selected buildings could not be filled.",
                        "선택한 건물 중 일부는 모서리를 채울 수 없습니다.")).show();
            }
        }
    }
}
