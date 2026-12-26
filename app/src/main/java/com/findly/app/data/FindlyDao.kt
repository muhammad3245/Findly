package com.findly.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FindlyDao {
    @Query("SELECT * FROM paired_devices ORDER BY pairedAtMs DESC")
    fun observePairedDevices(): Flow<List<PairedDeviceEntity>>

    @Query("SELECT * FROM paired_devices ORDER BY pairedAtMs DESC")
    suspend fun getPairedDevicesOnce(): List<PairedDeviceEntity>

    @Query("SELECT * FROM paired_devices WHERE deviceId = :deviceId LIMIT 1")
    fun observeDevice(deviceId: String): Flow<PairedDeviceEntity?>

    @Query("SELECT * FROM paired_devices WHERE deviceId = :deviceId LIMIT 1")
    suspend fun getDeviceOnce(deviceId: String): PairedDeviceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevice(device: PairedDeviceEntity)

    @Update
    suspend fun updateDevice(device: PairedDeviceEntity)

    @Query("DELETE FROM paired_devices WHERE deviceId = :deviceId")
    suspend fun deleteDevice(deviceId: String)

    @Insert
    suspend fun insertDiscoveryEvent(event: DiscoveryEventEntity)

    @Query("SELECT * FROM discovery_events WHERE deviceId = :deviceId ORDER BY timestampMs DESC LIMIT 100")
    fun observeDiscoveryEvents(deviceId: String): Flow<List<DiscoveryEventEntity>>

    @Query("SELECT * FROM discovery_events ORDER BY timestampMs DESC LIMIT 150")
    fun observeAllDiscoveryEvents(): Flow<List<DiscoveryEventEntity>>

    @Insert
    suspend fun insertLocationRecord(record: LocationRecordEntity)

    @Query("SELECT * FROM location_records WHERE deviceId = :deviceId ORDER BY timestampMs DESC LIMIT 50")
    fun observeLocationRecords(deviceId: String): Flow<List<LocationRecordEntity>>

    @Insert
    suspend fun insertTimelineEvent(event: ConnectionTimelineEntity)

    @Query("SELECT * FROM connection_timeline WHERE deviceId = :deviceId ORDER BY timestampMs DESC LIMIT 120")
    fun observeTimeline(deviceId: String): Flow<List<ConnectionTimelineEntity>>

    @Query("SELECT * FROM connection_timeline ORDER BY timestampMs DESC LIMIT 150")
    fun observeAllTimeline(): Flow<List<ConnectionTimelineEntity>>

    @Query("DELETE FROM discovery_events WHERE deviceId = :deviceId")
    suspend fun clearDiscoveryForDevice(deviceId: String)

    @Query("DELETE FROM location_records WHERE deviceId = :deviceId")
    suspend fun clearLocationsForDevice(deviceId: String)

    @Query("DELETE FROM connection_timeline WHERE deviceId = :deviceId")
    suspend fun clearTimelineForDevice(deviceId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoomFingerprint(room: RoomFingerprintEntity)

    @Query("SELECT * FROM room_fingerprints ORDER BY calibratedAtMs DESC")
    fun observeRoomFingerprints(): Flow<List<RoomFingerprintEntity>>

    @Query("SELECT * FROM room_fingerprints")
    suspend fun getRoomFingerprintsOnce(): List<RoomFingerprintEntity>

    @Query("DELETE FROM room_fingerprints WHERE id = :id")
    suspend fun deleteRoomFingerprint(id: Long)
}
