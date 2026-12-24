package io.github.vndmtrx.frota.bdd;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectDirectories;
import org.junit.platform.suite.api.Suite;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;

@Suite
@IncludeEngines("cucumber")
@SelectDirectories("../docs/bdd")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "io.github.vndmtrx.frota.bdd")
public class CucumberBddTest {
}
