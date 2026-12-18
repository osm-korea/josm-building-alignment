package org.openstreetmap.josm.plugins.buildingalignment;

import static org.openstreetmap.josm.tools.I18n.tr;
import static org.openstreetmap.josm.tools.I18n.trn;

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

final class AlignBuildingsAction extends JosmAction {
    private static final long serialVersionUID = 1L;

    AlignBuildingsAction() {
        super(tr("Align Selected Buildings"), null, tr("Rotate selected buildings to share an orientation"),
                Shortcut.registerShortcut("buildingalignment:align", tr("Tools: {0}", tr("Align Selected Buildings")),
                        KeyEvent.VK_A, Shortcut.ALT_CTRL_SHIFT), false);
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
                && selection.stream().filter(BuildingAlignment::isBuilding).limit(2).count() == 2);
    }

    @Override
    public void actionPerformed(ActionEvent event) {
        if (!isEnabled()) {
            return;
        }
        var dataSet = getLayerManager().getEditDataSet();
        if (dataSet == null || dataSet.isLocked()) {
            return;
        }
        var result = BuildingAlignment.plan(dataSet, ProjectionRegistry.getProjection());
        if (result.command() != null) {
            UndoRedoHandler.getInstance().add(result.command());
        }
        if (result.eligible() < 2) {
            new Notification(tr("Select at least two separate buildings with a clear wall direction.")).show();
        } else if (result.skipped() > 0) {
            new Notification(trn("Skipped {0} building that could not be rotated independently.",
                    "Skipped {0} buildings that could not be rotated independently.", result.skipped(), result.skipped())).show();
        } else if (result.command() == null) {
            new Notification(tr("The selected buildings already share an orientation.")).show();
        }
    }
}
