package com.example.sharedhub.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.sharedhub.data.ClientRepository
import com.example.sharedhub.data.FirebaseSyncRepository
import com.example.sharedhub.data.HostRepository
import com.example.sharedhub.data.SharedFile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.net.Inet4Address
import java.net.NetworkInterface
import javax.inject.Inject

@HiltViewModel
class HostViewModel @Inject constructor(
    private val hostRepository: HostRepository,
    private val firebaseRepo: FirebaseSyncRepository
) : ViewModel() {

    private val _serverStatus = MutableStateFlow("Stopped")
    val serverStatus = _serverStatus.asStateFlow()

    private val _ipAddress = MutableStateFlow(getIpAddress())
    val ipAddress = _ipAddress.asStateFlow()

    fun setRootAndStart(uri: Uri) {
        hostRepository.setRootFolder(uri)
        startServer()
    }

    private fun startServer() {
        try {
            hostRepository.startServer()
            _serverStatus.value = "Running on port 8080"
        } catch (e: Exception) {
            _serverStatus.value = "Error: ${e.message}"
        }
    }

    fun syncToCloud(uri: Uri, name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            firebaseRepo.uploadFile(uri, name)
        }
    }


    private fun getIpAddress(): String {
        val en = NetworkInterface.getNetworkInterfaces()
        while (en.hasMoreElements()) {
            val intf = en.nextElement()
            val enumIpAddr = intf.inetAddresses
            while (enumIpAddr.hasMoreElements()) {
                val inetAddress = enumIpAddr.nextElement()
                if (!inetAddress.isLoopbackAddress && inetAddress is Inet4Address) {
                    return inetAddress.hostAddress?.toString() ?: ""
                }
            }
        }
        return "Unavailable"
    }

    override fun onCleared() {
        super.onCleared()
        hostRepository.stopServer()
    }
}

@HiltViewModel
class ClientViewModel @Inject constructor(
    private val clientRepository: ClientRepository,
    private val firebaseRepo: FirebaseSyncRepository
) : ViewModel() {

    private val _files = MutableStateFlow<List<SharedFile>>(emptyList())
    val files = _files.asStateFlow()

    private val _status = MutableStateFlow("Idle")
    val status = _status.asStateFlow()

    fun connectToHost(ip: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _status.value = "Connecting..."
            val result = clientRepository.listFiles(ip)
            result.onSuccess {
                _files.value = it
                _status.value = "Connected"
            }.onFailure {
                _status.value = "Failed: ${it.message}"
            }
        }
    }

    fun fetchCloudFiles() {
        viewModelScope.launch {
            val cloudFiles = firebaseRepo.getCloudFiles()
            _files.value = cloudFiles
        }
    }
}