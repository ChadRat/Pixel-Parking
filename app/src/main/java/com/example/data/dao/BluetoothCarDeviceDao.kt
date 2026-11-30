package com.example.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.entity.BluetoothCarDevice
import kotlinx.coroutines.flow.Flow

@Dao
interface BluetoothCarDeviceDao {
    @Query("SELECT * FROM bluetooth_devices ORDER BY lastConnectedTimestamp DESC")
    fun getAllDevices(): Flow<List<BluetoothCarDevice>>

    @Query("SELECT * FROM bluetooth_devices ORDER BY lastConnectedTimestamp DESC")
    suspend fun getAllDevicesDirect(): List<BluetoothCarDevice>

    @Query("SELECT * FROM bluetooth_devices WHERE isMonitoredCar = 1")
    fun getMonitoredDevices(): Flow<List<BluetoothCarDevice>>

    @Query("SELECT * FROM bluetooth_devices WHERE isMonitoredCar = 1")
    suspend fun getMonitoredDevicesDirect(): List<BluetoothCarDevice>

    @Query("SELECT * FROM bluetooth_devices WHERE isMonitoredCar = 1")
    fun getMonitoredDevicesBlocking(): List<BluetoothCarDevice>

    @Query("SELECT * FROM bluetooth_devices WHERE isMonitoredCar = 1 LIMIT 1")
    suspend fun getSelectedMonitoredDevice(): BluetoothCarDevice?

    @Query("SELECT * FROM bluetooth_devices WHERE isMonitoredCar = 1 LIMIT 1")
    fun getSelectedMonitoredDeviceFlow(): Flow<BluetoothCarDevice?>

    @Query("UPDATE bluetooth_devices SET isMonitoredCar = 0")
    suspend fun clearAllMonitoredStatus()

    @Query("UPDATE bluetooth_devices SET isMonitoredCar = 1 WHERE UPPER(address) = UPPER(:address)")
    suspend fun setSoleMonitoredDevice(address: String)

    @Query("SELECT * FROM bluetooth_devices WHERE UPPER(address) = UPPER(:address) OR REPLACE(REPLACE(UPPER(address), ':', ''), '-', '') = REPLACE(REPLACE(UPPER(:address), ':', ''), '-', '') LIMIT 1")
    suspend fun getDeviceByAddress(address: String): BluetoothCarDevice?

    @Query("SELECT * FROM bluetooth_devices WHERE UPPER(name) = UPPER(:name) OR UPPER(originalName) = UPPER(:name) LIMIT 1")
    suspend fun getDeviceByNameOrOriginalName(name: String): BluetoothCarDevice?

    @Query("UPDATE bluetooth_devices SET name = :name, isCustomRenamed = 1 WHERE UPPER(address) = UPPER(:address)")
    suspend fun updateDeviceName(address: String, name: String)

    @Query("UPDATE bluetooth_devices SET name = :name, originalName = CASE WHEN originalName IS NULL OR originalName = '' THEN :originalName ELSE originalName END, isCustomRenamed = 1 WHERE UPPER(address) = UPPER(:address)")
    suspend fun updateDeviceNameAndOriginal(address: String, name: String, originalName: String)

    @Query("UPDATE bluetooth_devices SET isMonitoredCar = :isMonitored WHERE UPPER(address) = UPPER(:address)")
    suspend fun setDeviceMonitoredState(address: String, isMonitored: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(device: BluetoothCarDevice)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllDevices(devices: List<BluetoothCarDevice>)

    @Update
    suspend fun update(device: BluetoothCarDevice)

    @Query("DELETE FROM bluetooth_devices WHERE UPPER(address) = UPPER(:address)")
    suspend fun deleteDevice(address: String)

    @Query("DELETE FROM bluetooth_devices")
    suspend fun clearAllDevices()
}
