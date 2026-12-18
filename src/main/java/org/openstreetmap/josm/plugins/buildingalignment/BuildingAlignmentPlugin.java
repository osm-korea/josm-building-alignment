package org.openstreetmap.josm.plugins.buildingalignment;

import java.util.Locale;

import org.openstreetmap.josm.gui.MainApplication;
import org.openstreetmap.josm.gui.MainMenu;
import org.openstreetmap.josm.plugins.Plugin;
import org.openstreetmap.josm.plugins.PluginInformation;

/** Installs the building alignment action in the JOSM Tools menu. */
public final class BuildingAlignmentPlugin extends Plugin {
    public BuildingAlignmentPlugin(PluginInformation info) {
        super(info);
        MainMenu.add(MainApplication.getMenu().toolsMenu, new AlignBuildingsAction());
        MainMenu.add(MainApplication.getMenu().toolsMenu, new FillBuildingCornerAction());
    }

    static String text(String english, String korean) {
        return "ko".equals(Locale.getDefault().getLanguage()) ? korean : english;
    }
}
