package pl.drugplanner.data.catalog

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase

@Entity(tableName = "CatalogProduct", indices = [Index("country")])
data class CatalogProduct(
    @PrimaryKey val id: String,
    val name: String,
    val commonName: String?,
    val strength: String?,
    val form: String?,
    val atc: String?,
    val rxStatus: String?,
    val country: String,
)

@Entity(tableName = "CatalogPack", indices = [Index("productId")])
data class CatalogPack(
    @PrimaryKey val ean: String,
    val productId: String,
    val packSize: Double?,
    val packUnit: String?,
    val description: String?,
)

/** Tabela wyszukiwania: znormalizowana nazwa, nazwa powszechna i moc. */
@Fts4(notIndexed = ["productId"])
@Entity(tableName = "CatalogSearch")
data class CatalogSearch(
    val productId: String,
    val searchText: String,
)

data class CatalogHit(
    val id: String,
    val name: String,
    val commonName: String?,
    val strength: String?,
    val form: String?,
)

@Dao
interface CatalogDao {
    @Query(
        """SELECT p.id, p.name, p.commonName, p.strength, p.form FROM CatalogSearch s
        JOIN CatalogProduct p ON p.id = s.productId
        WHERE CatalogSearch MATCH :ftsQuery AND p.country = :country
        ORDER BY length(p.name), p.name LIMIT :limit""",
    )
    suspend fun search(
        ftsQuery: String,
        country: String,
        limit: Int,
    ): List<CatalogHit>

    @Query("SELECT * FROM CatalogProduct WHERE id = :id")
    suspend fun product(id: String): CatalogProduct?

    @Query("SELECT * FROM CatalogPack WHERE ean = :ean")
    suspend fun pack(ean: String): CatalogPack?

    @Query("SELECT * FROM CatalogPack WHERE productId = :productId ORDER BY packSize")
    suspend fun packsFor(productId: String): List<CatalogPack>

    @Query("SELECT COUNT(*) FROM CatalogProduct")
    suspend fun productCount(): Int

    // Zapisy tylko dla testów; aplikacja traktuje katalog jako tylko do odczytu.
    @Insert
    suspend fun insertProducts(items: List<CatalogProduct>)

    @Insert
    suspend fun insertPacks(items: List<CatalogPack>)

    @Insert
    suspend fun insertSearch(items: List<CatalogSearch>)
}

/** Osobna baza katalogu (catalog.db), budowana na urządzeniu przez [CatalogBuilder], potem tylko do odczytu. */
@Database(
    entities = [CatalogProduct::class, CatalogPack::class, CatalogSearch::class],
    version = CatalogDatabase.VERSION,
    exportSchema = true,
)
abstract class CatalogDatabase : RoomDatabase() {
    abstract fun catalogDao(): CatalogDao

    companion object {
        const val NAME = "catalog.db"
        const val ASSET = "catalog/catalog.db"
        const val VERSION = 1
    }
}
