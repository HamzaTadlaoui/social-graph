package io.github.hamzatadlaoui.socialgraph.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonDateDao {

    @Query("SELECT * FROM person_dates WHERE personId = :personId ORDER BY date, createdAt")
    fun datesOf(personId: String): Flow<List<PersonDateEntity>>

    @Query("SELECT * FROM person_dates")
    fun all(): Flow<List<PersonDateEntity>>

    @Query("SELECT * FROM person_dates")
    suspend fun snapshot(): List<PersonDateEntity>

    @Upsert
    suspend fun upsert(date: PersonDateEntity)

    @Upsert
    suspend fun upsertAll(dates: List<PersonDateEntity>)

    @Query("DELETE FROM person_dates WHERE id = :id")
    suspend fun delete(id: String)
}
