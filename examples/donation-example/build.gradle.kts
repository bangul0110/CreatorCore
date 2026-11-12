plugins {
    id("creatorcore.jvm")
    application
}

dependencies {
    implementation(project(":core"))
}

application {
    mainClass = "creatorcore.example.donation.DonationExampleKt"
}
