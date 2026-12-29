pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "PingBack"

include(
    ":app",
    ":core:model",
    ":core:designsystem",
    ":core:database",
    ":core:datastore",
    ":core:permissions",
    ":core:notifications",
    ":core:scheduler",
    ":core:ads",
    ":core:billing",
    ":service:notificationlistener",
    ":feature:onboarding",
    ":feature:dashboard",
    ":feature:appselection",
    ":feature:rules",
    ":feature:activity",
    ":feature:quiethours",
    ":feature:settings",
)
