plugins {
    id("buildsrc.convention.kotlin-jvm")
}

dependencies {
    implementation(project(":core-api"))
    implementation(project(":sc4-semantics"))
    implementation(libs.kotlinLogging)
    implementation(libs.scdbpf)
    // scdbpf marks these optional: jsquish does DXT, parboiled parses text exemplars and SC4PATHS.
    implementation(libs.jsquish)
    runtimeOnly(libs.parboiledScala)
    implementation(libs.kotlinxSerialization)
    testImplementation(platform(libs.junitBom))
    testImplementation(libs.junitJupiter)
    testImplementation(kotlin("test"))
}
