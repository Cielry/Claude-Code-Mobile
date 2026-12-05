package com.lyuan.cc.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val directory: String,
    val runtimeVersion: String? = null,
    val providerId: String? = null,
    val modelId: String? = null,
    val smallModelId: String? = null,
    val effort: String? = null,
    val extraEnvJson: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "providers")
data class ProviderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val baseUrl: String,
    val authType: String,
    @ColumnInfo(defaultValue = "'anthropic'")
    val protocol: String = ProviderProtocol.ANTHROPIC.wire,
    val credentialAlias: String? = null,
    val credentialCipher: String? = null,
    val modelsJson: String = "[]",
    val smallModelId: String? = null,
    val extraEnvJson: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "conversations",
    indices = [Index("projectId"), Index("archived")],
)
data class ConversationEntity(
    @PrimaryKey val id: String,
    val projectId: String? = null,
    val title: String,
    val cliSessionId: String? = null,
    val providerId: String? = null,
    val modelId: String? = null,
    val effort: String? = null,
    val archived: Boolean = false,
    val status: String = "idle",
    val workspacePath: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "workbench_sessions", indices = [Index("updatedAt")])
data class WorkbenchSessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Dao
interface WorkbenchSessionDao {
    @Query("SELECT * FROM workbench_sessions ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<WorkbenchSessionEntity>>

    @Query("SELECT * FROM workbench_sessions WHERE id = :id")
    suspend fun find(id: String): WorkbenchSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: WorkbenchSessionEntity)

    @Query("UPDATE workbench_sessions SET updatedAt = :now WHERE id = :id")
    suspend fun touch(id: String, now: Long)

    @Query("DELETE FROM workbench_sessions WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun find(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface ProviderDao {
    @Query("SELECT * FROM providers ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ProviderEntity>>

    @Query("SELECT * FROM providers WHERE id = :id")
    suspend fun find(id: String): ProviderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(provider: ProviderEntity)

    @Query("DELETE FROM providers WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations WHERE archived = 0 ORDER BY updatedAt DESC")
    fun observeActive(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE archived = 1 ORDER BY updatedAt DESC")
    fun observeArchived(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE projectId = :projectId ORDER BY updatedAt DESC")
    fun observeByProject(projectId: String): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE id = :id")
    suspend fun find(id: String): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(conversation: ConversationEntity)

    @Query("UPDATE conversations SET archived = :archived, updatedAt = :now WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean, now: Long)

    @Update
    suspend fun update(conversation: ConversationEntity)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(
    entities = [
        ProjectEntity::class,
        ProviderEntity::class,
        ConversationEntity::class,
        WorkbenchSessionEntity::class,
    ],
    version = 6,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun providerDao(): ProviderDao
    abstract fun conversationDao(): ConversationDao
    abstract fun workbenchSessionDao(): WorkbenchSessionDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        /** v3 为服务商增加接口协议，默认沿用 Anthropic，保留已有配置。 */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE providers ADD COLUMN protocol TEXT NOT NULL DEFAULT 'anthropic'"
                )
            }
        }

        /** v4 增加工作台终端会话表，原有对话与配置不动。 */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `workbench_sessions` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `workspacePath` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_workbench_sessions_updatedAt` " +
                        "ON `workbench_sessions` (`updatedAt`)"
                )
            }
        }

        /** v5 去掉工作台探测阶段遗留的 shellMode 列。 */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `workbench_sessions_new` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `workspacePath` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "INSERT OR REPLACE INTO `workbench_sessions_new` " +
                        "(`id`,`title`,`workspacePath`,`createdAt`,`updatedAt`) " +
                        "SELECT `id`,`title`,`workspacePath`,`createdAt`,`updatedAt` " +
                        "FROM `workbench_sessions`"
                )
                db.execSQL("DROP TABLE `workbench_sessions`")
                db.execSQL(
                    "ALTER TABLE `workbench_sessions_new` RENAME TO `workbench_sessions`"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_workbench_sessions_updatedAt` " +
                        "ON `workbench_sessions` (`updatedAt`)"
                )
            }
        }

        /** v6 工作台终端不再使用工作区，去掉 workspacePath 列。 */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `workbench_sessions_new` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "INSERT OR REPLACE INTO `workbench_sessions_new` " +
                        "(`id`,`title`,`createdAt`,`updatedAt`) " +
                        "SELECT `id`,`title`,`createdAt`,`updatedAt` " +
                        "FROM `workbench_sessions`"
                )
                db.execSQL("DROP TABLE `workbench_sessions`")
                db.execSQL(
                    "ALTER TABLE `workbench_sessions_new` RENAME TO `workbench_sessions`"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_workbench_sessions_updatedAt` " +
                        "ON `workbench_sessions` (`updatedAt`)"
                )
            }
        }

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "ccm.db",
                ).addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    // 仅 v1 及更早版本没有迁移路径；v2 用户走上面的显式迁移。
                    .fallbackToDestructiveMigrationFrom(1)
                    .build()
                    .also { instance = it }
            }
    }
}