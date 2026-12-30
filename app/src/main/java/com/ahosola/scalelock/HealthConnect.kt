package com.ahosola.scalelock

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.CancellationException
import java.time.ZonedDateTime

object HealthConnect {

    val PERMISSION = HealthPermission.getReadPermission(WeightRecord::class)

    enum class Status { READY, NEEDS_PERMISSION, NEEDS_INSTALL, UNSUPPORTED }

    suspend fun status(context: Context): Status =
        when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_AVAILABLE -> try {
                val granted = HealthConnectClient.getOrCreate(context)
                    .permissionController.getGrantedPermissions()
                if (PERMISSION in granted) Status.READY else Status.NEEDS_PERMISSION
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Status.NEEDS_PERMISSION
            }
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> Status.NEEDS_INSTALL
            else -> Status.UNSUPPORTED
        }

    fun installIntent() = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata")
    )

    enum class Check { FOUND, NOT_FOUND, FAILED }

    /**
     * Looks for a weigh-in from this morning. Only its time, and which app wrote it, are used;
     * the weight value is never read out of the record.
     */
    suspend fun checkToday(context: Context, now: ZonedDateTime = ZonedDateTime.now()): Check {
        val prefs = Prefs(context)
        return try {
            val from = LockRules.earliestWeighIn(now, prefs.config)
            val until = now.toInstant()
            if (!from.isBefore(until)) return Check.NOT_FOUND
            val first = HealthConnectClient.getOrCreate(context).readRecords(
                ReadRecordsRequest(
                    recordType = WeightRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(from, until)
                )
            ).records.minByOrNull { it.time } ?: return Check.NOT_FOUND

            prefs.weighedInAt = first.time
            if (prefs.scaleApp == null) {
                prefs.scaleApp = first.metadata.dataOrigin.packageName
                    .takeIf { it.isNotEmpty() && it != context.packageName }
            }
            Check.FOUND
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Check.FAILED
        }
    }
}
