// A module that formats through ICU4J. Semantica builds against the newest ICU4J and supports the oldest one a
// platform it serves holds its code to (catalog version icu4j-oldest: Minecraft 1.21.1 pins ICU4J 73.2). testOldestIcu
// runs the module's tests again on that one, and check runs it, so a call only a newer ICU4J has fails this build
// instead of a server.
plugins {
    java
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
val oldestIcu = libs.findVersion("icu4j-oldest").get().requiredVersion

val oldestIcuRuntime = configurations.testRuntimeClasspath.map { runtime ->
    runtime.copyRecursive().apply {
        resolutionStrategy.force("com.ibm.icu:icu4j:$oldestIcu")
    }
}

val testOldestIcu = tasks.register<Test>("testOldestIcu") {
    description = "Runs the tests on ICU4J $oldestIcu, the oldest ICU4J Semantica supports."
    group = LifecycleBasePlugin.VERIFICATION_GROUP

    val test = sourceSets.test.get()
    testClassesDirs = test.output.classesDirs
    classpath = test.output + sourceSets.main.get().output + files(oldestIcuRuntime)
    shouldRunAfter(tasks.test)
}

tasks.check {
    dependsOn(testOldestIcu)
}
