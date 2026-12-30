package com.miscalebridge.app.history

enum class HealthConnectCopy { OWN, POSSIBLY_OWN, OTHER_APPS }

fun MeasurementHistory.Entry.healthConnectCopy(ownPackage: String): HealthConnectCopy = when {
    isImported -> if (dataOriginPackageName == ownPackage) HealthConnectCopy.OWN else HealthConnectCopy.OTHER_APPS
    isInHealthConnect -> HealthConnectCopy.OWN
    else -> HealthConnectCopy.POSSIBLY_OWN
}

enum class DeletionStep { DELETE_BOTH, DELETE_HERE, REFUSE }

inline fun deletionStep(copy: HealthConnectCopy, canWrite: () -> Boolean): DeletionStep = when (copy) {
    HealthConnectCopy.OWN -> if (canWrite()) DeletionStep.DELETE_BOTH else DeletionStep.REFUSE
    HealthConnectCopy.POSSIBLY_OWN -> if (canWrite()) DeletionStep.DELETE_BOTH else DeletionStep.DELETE_HERE
    HealthConnectCopy.OTHER_APPS -> DeletionStep.DELETE_HERE
}
