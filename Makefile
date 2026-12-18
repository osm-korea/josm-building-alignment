JOSM_JAR ?= /usr/share/josm-bin/lib/josm-bin.jar
JAVAC ?= javac
JAVA ?= java
JAR ?= jar

SOURCES := $(shell find src/main/java -name '*.java')
TEST_SOURCES := $(shell find src/test/java -name '*.java')
PLUGIN := build/buildingalignment.jar

.PHONY: all check

all: $(PLUGIN)

$(PLUGIN): $(SOURCES) manifest.mf Makefile $(JOSM_JAR)
	mkdir -p build/classes
	$(JAVAC) --release 17 -encoding UTF-8 -cp "$(JOSM_JAR)" -d build/classes $(SOURCES)
	$(JAR) --create --file "$@" --manifest manifest.mf -C build/classes .

check: $(PLUGIN)
	mkdir -p build/test-classes
	$(JAVAC) --release 17 -encoding UTF-8 -cp "$(JOSM_JAR):$(PLUGIN)" -d build/test-classes $(TEST_SOURCES)
	$(JAVA) -Djava.awt.headless=true -cp "$(JOSM_JAR):$(PLUGIN):build/test-classes" org.openstreetmap.josm.plugins.buildingalignment.BuildingAlignmentTest "$(PLUGIN)"
