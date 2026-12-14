package com.app.mrds.core.database

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "post_index")
data class PostIndexEntry(
    @PrimaryKey val postId: String,
    val title: String,
    val author: String?,
    val category: String?,
    val indexedAtEpochMillis: Long,
)

@Dao
interface PostIndexDao {
    @Upsert
    suspend fun upsert(entry: PostIndexEntry)

    @Query("SELECT * FROM post_index WHERE postId = :postId")
    suspend fun find(postId: String): PostIndexEntry?

    @Query("SELECT * FROM post_index WHERE postId = :postId")
    fun observeById(postId: String): Flow<PostIndexEntry?>
}
