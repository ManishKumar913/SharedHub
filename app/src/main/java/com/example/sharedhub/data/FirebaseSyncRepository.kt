package com.example.sharedhub.data

import android.net.Uri
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirebaseSyncRepository @Inject constructor() {
    private val storage = FirebaseStorage.getInstance()
    private val db = FirebaseDatabase.getInstance()


    suspend fun uploadFile(fileUri: Uri, fileName: String) {
        val storageRef = storage.reference.child("shared_files/$fileName")


        storageRef.putFile(fileUri).await()
        val downloadUrl = storageRef.downloadUrl.await().toString()

        val fileMeta = mapOf(
            "name" to fileName,
            "url" to downloadUrl,
            "timestamp" to System.currentTimeMillis()
        )
        db.getReference("files").push().setValue(fileMeta).await()
    }

    suspend fun getCloudFiles(): List<SharedFile> {

        val snapshot = db.getReference("files").get().await()
        val list = mutableListOf<SharedFile>()

        snapshot.children.forEach { doc ->
            val name = doc.child("name").value as? String ?: "Unknown"
            list.add(SharedFile(name, 0, false, "cloud", null))
        }
        return list
    }
}