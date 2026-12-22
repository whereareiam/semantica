plugins {
    id("module-java")
    id("packaging-publication")
}

description = "Semantica's messages and values as fields of the models Configura reads and writes"

dependencies {
    api(projects.semanticaApi)
    api(libs.configura)
}

dependencies {
    testImplementation(projects.semanticaCommon)
    testImplementation(projects.semanticaTesting)
    testImplementation(projects.syntaxIcu)
}
