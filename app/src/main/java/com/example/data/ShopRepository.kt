package com.example.data

import android.content.Context
import com.example.R
import com.example.util.EthiopianCalendar
import com.example.util.SecurityUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ShopRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun shopRef(shopId: String) = db.collection("shops").document(shopId)

    private inline fun <reified T> observeSubcollection(
        shopId: String,
        collectionName: String
    ): Flow<List<T>> {
        val uid = requireUserId()
        val path = "shops/$shopId/$collectionName"
        return shopRef(shopId).collection(collectionName)
            .snapshots()
            .map { snap ->
                snap.toObjects(T::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val toLog = firestoreError ?: (error as? Exception)
                if (toLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(toLog, OperationType.LIST, path)
                }
                throw error
            }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> {
        val uid = requireUserId()
        val path = "users/$userId"
        return db.collection("users").document(userId)
            .snapshots()
            .map { snap ->
                if (snap.exists()) snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                else null
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val toLog = firestoreError ?: (error as? Exception)
                if (toLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(toLog, OperationType.GET, path)
                }
                throw error
            }
    }

    fun observeShop(shopId: String): Flow<Shop?> {
        val uid = requireUserId()
        val path = "shops/$shopId"
        return shopRef(shopId)
            .snapshots()
            .map { snap ->
                if (snap.exists()) snap.toObject(Shop::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                else null
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val toLog = firestoreError ?: (error as? Exception)
                if (toLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(toLog, OperationType.GET, path)
                }
                throw error
            }
    }

    fun observeLocations(shopId: String): Flow<List<StockLocation>> =
        observeSubcollection(shopId, "locations")

    fun observeItems(shopId: String): Flow<List<InventoryItem>> =
        observeSubcollection(shopId, "items")

    fun observeSales(shopId: String): Flow<List<SaleRecord>> =
        observeSubcollection(shopId, "sales")

    fun observeCredits(shopId: String): Flow<List<CreditRecord>> =
        observeSubcollection(shopId, "credits")

    fun observeWorkers(shopId: String): Flow<List<WorkerAccount>> =
        observeSubcollection(shopId, "workers")

    fun observeTasks(shopId: String): Flow<List<WorkerTask>> =
        observeSubcollection(shopId, "tasks")

    fun observeAttendance(shopId: String): Flow<List<AttendanceRecord>> =
        observeSubcollection(shopId, "attendance")

    fun observeActivities(shopId: String, ownerId: String): Flow<List<ActivityLog>> {
        val uid = requireUserId()
        val path = "shops/$shopId/activities"
        return shopRef(shopId).collection("activities")
            .whereEqualTo("ownerId", ownerId)
            .snapshots()
            .map { snap ->
                snap.toObjects(ActivityLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val toLog = firestoreError ?: (error as? Exception)
                if (toLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(toLog, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun bootstrapOrLoadShop(displayName: String): Result<BootstrapState> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val userPath = "users/$uid"
        return try {
            val userDoc = db.collection("users").document(uid).get().await()
            if (userDoc.exists()) {
                val activeShopId = userDoc.getString("activeShopId")
                val activeWorkerId = userDoc.getString("activeWorkerId")?.takeIf { it.isNotBlank() }
                if (!activeShopId.isNullOrBlank()) {
                    val shopSnap = shopRef(activeShopId).get().await()
                    if (shopSnap.exists()) {
                        return Result.success(BootstrapState(activeShopId, activeWorkerId))
                    }
                }
            }

            // Create new shop workspace + default Shop location
            val shopId = "shop_${SecurityUtils.sanitizeId(uid).take(24)}"
            val safeName = displayName.trim().ifBlank { "Admin" }.take(80)
            val shopTitle = "$safeName's Shop".take(80)
            val batch = db.batch()
            batch.set(
                shopRef(shopId),
                mapOf(
                    "ownerId" to uid,
                    "memberUids" to listOf(uid),
                    "name" to shopTitle,
                    "adminPinHash" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val userRef = db.collection("users").document(uid)
            val authEmail = auth.currentUser?.email?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.take(120)
            if (userDoc.exists()) {
                val userUpdates = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "activeShopId" to shopId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (authEmail != null && userDoc.getString("email").isNullOrBlank()) {
                    userUpdates["email"] = authEmail
                }
                batch.update(userRef, userUpdates)
            } else {
                val userPayload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to authEmail,
                    "activeShopId" to shopId,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                batch.set(userRef, userPayload)
            }
            val mainShopLocRef = shopRef(shopId).collection("locations").document("loc_main_shop")
            batch.set(
                mainShopLocRef,
                mapOf(
                    "shopId" to shopId,
                    "ownerId" to uid,
                    "memberUids" to listOf(uid),
                    "name" to "Main Shop",
                    "locationType" to LocationType.SHOP.name,
                    "description" to "Primary retail shop counter",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(BootstrapState(shopId, null))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userPath)
            Result.failure(e)
        }
    }

    private fun emailInviteDocId(email: String): String =
        "email_${SecurityUtils.sha256(email.trim().lowercase()).take(40)}"

    suspend fun joinShopWithInvite(
        inviteCodeRaw: String,
        workerIdentifierRaw: String,
        passwordRaw: String,
        displayName: String
    ): Result<JoinShopResult> {
        val rawCode = inviteCodeRaw.trim().uppercase()
        val identifier = workerIdentifierRaw.trim()
        val lookupCode = when {
            rawCode.isNotBlank() -> SecurityUtils.sanitizeId(rawCode)
            identifier.contains("@") -> emailInviteDocId(identifier)
            else -> ""
        }
        return try {
            val uid = requireUserId()
            require(identifier.isNotBlank() && passwordRaw.isNotBlank()) { "Email/Username and password are required" }
            require(lookupCode.isNotBlank()) { "Enter your Email & Password (or an Invite Code + Username)" }

            val inviteSnap = db.collection("invites").document(lookupCode).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("No matching worker invite found for those credentials"))
            }
            val invite = inviteSnap.toObject(ShopInvite::class.java)
                ?: return Result.failure(IllegalArgumentException("Invite data invalid"))

            val matchesIdentity = invite.workerUsername.equals(identifier, ignoreCase = true) ||
                (invite.workerEmail?.equals(identifier, ignoreCase = true) == true)
            if (!matchesIdentity || invite.passcodeHash != SecurityUtils.sha256(passwordRaw)) {
                return Result.failure(IllegalArgumentException("Email/Username or password does not match"))
            }

            shopRef(invite.shopId).update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "lastInviteCode" to lookupCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val userRef = db.collection("users").document(uid)
            val existingUserDoc = userRef.get().await()
            if (existingUserDoc.exists()) {
                userRef.update(
                    mapOf(
                        "activeShopId" to invite.shopId,
                        "activeWorkerId" to invite.workerId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                userRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to displayName.trim().ifBlank { identifier }.take(80),
                        "activeShopId" to invite.shopId,
                        "activeWorkerId" to invite.workerId,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val workerRef = shopRef(invite.shopId).collection("workers").document(invite.workerId)
            workerRef.update(
                mapOf(
                    "linkedUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val workerSnap = workerRef.get().await()
            val workerAccount = if (workerSnap.exists()) {
                workerSnap.toObject(WorkerAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null

            Result.success(JoinShopResult(invite.shopId, workerAccount))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "invites/$lookupCode")
            Result.failure(e)
        }
    }

    suspend fun updateShopSettings(shop: Shop, newName: String, newAdminPin: String?): Result<Unit> {
        val path = "shops/${shop.id}"
        return try {
            val uid = requireUserId()
            check(shop.ownerId == uid) { "Only Admin can update shop settings" }
            val trimmed = newName.trim()
            require(trimmed.isNotEmpty() && trimmed.length <= 80) { "Shop name must be 1..80 chars" }

            val updates = mutableMapOf<String, Any>(
                "name" to trimmed,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newAdminPin != null) {
                updates["adminPinHash"] = if (newAdminPin.isBlank()) "" else SecurityUtils.sha256(newAdminPin)
            }
            shopRef(shop.id).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAdminAccountProfile(
        shop: Shop,
        displayName: String,
        email: String?,
        phone: String?,
        newPassword: String?,
        actor: StaffSession
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            check(shop.ownerId == uid && actor.isAdminSession) { "Only Admin can update Admin account profile" }
            val cleanName = displayName.trim().ifBlank { actor.actorName }.take(80)
            require(cleanName.isNotEmpty() && cleanName.length <= 80) { "Display name must be 1..80 chars" }
            val cleanEmail = email?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.take(120)
            val cleanPhone = phone?.trim()?.takeIf { it.isNotEmpty() }?.take(40)
            val cleanPin = newPassword?.takeIf { it.isNotEmpty() }?.also { pw ->
                require(pw.length >= 4) { "Admin password / PIN must be at least 4 characters" }
            }

            val userRef = db.collection("users").document(uid)
            val existingUserSnap = userRef.get().await()

            val batch = db.batch()
            if (existingUserSnap.exists()) {
                val userUpdates = mutableMapOf<String, Any>(
                    "displayName" to cleanName,
                    "activeShopId" to shop.id,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanEmail != null) {
                    userUpdates["email"] = cleanEmail
                } else if (existingUserSnap.contains("email")) {
                    userUpdates["email"] = FieldValue.delete()
                }
                if (cleanPhone != null) {
                    userUpdates["phone"] = cleanPhone
                } else if (existingUserSnap.contains("phone")) {
                    userUpdates["phone"] = FieldValue.delete()
                }
                batch.update(userRef, userUpdates)
            } else {
                val userPayload = mapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "email" to cleanEmail,
                    "phone" to cleanPhone,
                    "activeShopId" to shop.id,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                batch.set(userRef, userPayload)
            }

            if (cleanPin != null) {
                batch.update(
                    shopRef(shop.id),
                    mapOf(
                        "adminPinHash" to SecurityUtils.sha256(cleanPin),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            appendActivityToBatch(
                batch, shop, actor, "PROFILE_UPDATE",
                "Admin updated profile settings ($cleanName)",
                null, 0.0
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addLocation(
        shop: Shop,
        name: String,
        type: LocationType,
        description: String?,
        actor: StaffSession
    ): Result<Unit> {
        val path = "shops/${shop.id}/locations"
        return try {
            requireUserId()
            check(actor.canAddStock) { "Permission required: Add Store / Stock" }
            val trimmed = name.trim()
            require(trimmed.isNotEmpty() && trimmed.length <= 80) { "Location name must be 1..80 chars" }

            val batch = db.batch()
            val locRef = shopRef(shop.id).collection("locations").document()
            val payload = mapOf(
                "shopId" to shop.id,
                "ownerId" to shop.ownerId,
                "memberUids" to shop.memberUids,
                "name" to trimmed,
                "locationType" to type.name,
                "description" to description?.trim()?.takeIf { it.isNotEmpty() }?.take(200),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            batch.set(locRef, payload)

            appendActivityToBatch(
                batch, shop, actor, "STOCK_ADD",
                "Added ${type.name.lowercase()} location: $trimmed",
                trimmed, 0.0
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteLocation(
        shop: Shop,
        location: StockLocation,
        actor: StaffSession
    ): Result<Unit> {
        val path = "shops/${shop.id}/locations/${location.id}"
        return try {
            requireUserId()
            check(actor.canDelete) { "Permission required: Delete" }
            shopRef(shop.id).collection("locations").document(location.id).delete().await()
            logActivityStandalone(
                shop, actor, "STOCK_DELETE",
                "Deleted ${location.locationType.lowercase()} '${location.name}'",
                location.name, 0.0
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addItem(
        shop: Shop,
        location: StockLocation,
        name: String,
        brand: String?,
        category: String?,
        quantity: Long,
        costPrice: Double,
        defaultSellingPrice: Double,
        lowStockThreshold: Long,
        actor: StaffSession
    ): Result<Unit> {
        val path = "shops/${shop.id}/items"
        return try {
            requireUserId()
            check(actor.canAddStock) { "Permission required: Add Item / Stock" }
            val trimmedName = name.trim()
            require(trimmedName.isNotEmpty() && trimmedName.length <= 120) { "Item name must be 1..120 chars" }
            require(quantity >= 0L && costPrice >= 0.0 && defaultSellingPrice >= 0.0) { "Values must be non-negative" }

            val batch = db.batch()
            val itemRef = shopRef(shop.id).collection("items").document()
            val payload = mapOf(
                "shopId" to shop.id,
                "ownerId" to shop.ownerId,
                "memberUids" to shop.memberUids,
                "locationId" to location.id,
                "locationName" to location.name,
                "name" to trimmedName,
                "brand" to brand?.trim()?.takeIf { it.isNotEmpty() }?.take(80),
                "category" to category?.trim()?.takeIf { it.isNotEmpty() }?.take(80),
                "quantity" to quantity,
                "costPrice" to costPrice,
                "defaultSellingPrice" to defaultSellingPrice,
                "lowStockThreshold" to lowStockThreshold.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            batch.set(itemRef, payload)

            appendActivityToBatch(
                batch, shop, actor, "STOCK_ADD",
                "Added $quantity × $trimmedName to ${location.name}",
                location.name, quantity * costPrice
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateItem(
        shop: Shop,
        item: InventoryItem,
        name: String,
        brand: String?,
        quantity: Long,
        costPrice: Double,
        defaultSellingPrice: Double,
        lowStockThreshold: Long,
        actor: StaffSession
    ): Result<Unit> {
        val path = "shops/${shop.id}/items/${item.id}"
        return try {
            requireUserId()
            check(actor.canEditStock) { "Permission required: Edit Stock" }
            val trimmedName = name.trim()
            require(trimmedName.isNotEmpty() && trimmedName.length <= 120) { "Item name must be 1..120 chars" }
            require(quantity >= 0L && costPrice >= 0.0 && defaultSellingPrice >= 0.0) { "Values must be non-negative" }

            val batch = db.batch()
            val itemRef = shopRef(shop.id).collection("items").document(item.id)
            val updates = mutableMapOf<String, Any>(
                "name" to trimmedName,
                "quantity" to quantity,
                "costPrice" to costPrice,
                "defaultSellingPrice" to defaultSellingPrice,
                "lowStockThreshold" to lowStockThreshold.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            brand?.trim()?.takeIf { it.isNotEmpty() }?.take(80)?.let { updates["brand"] = it }
            batch.update(itemRef, updates)
            appendActivityToBatch(
                batch, shop, actor, "STOCK_EDIT",
                "Updated $trimmedName (${item.locationName}): qty $quantity",
                item.locationName, 0.0
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteItem(shop: Shop, item: InventoryItem, actor: StaffSession): Result<Unit> {
        val path = "shops/${shop.id}/items/${item.id}"
        return try {
            requireUserId()
            check(actor.canDelete) { "Permission required: Delete" }
            shopRef(shop.id).collection("items").document(item.id).delete().await()
            logActivityStandalone(
                shop, actor, "STOCK_DELETE",
                "Deleted ${item.name} from ${item.locationName}",
                item.locationName, 0.0
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun transferItem(
        shop: Shop,
        sourceItem: InventoryItem,
        targetLocation: StockLocation,
        existingTargetItem: InventoryItem?,
        qtyToTransfer: Long,
        actor: StaffSession
    ): Result<Unit> {
        val path = "shops/${shop.id}/items/${sourceItem.id}"
        return try {
            requireUserId()
            check(actor.canEditStock) { "Permission required: Edit / Transfer Stock" }
            require(sourceItem.locationId != targetLocation.id) { "Target location must differ from source" }
            require(qtyToTransfer in 1L..sourceItem.quantity) { "Transfer quantity exceeds available stock" }

            val batch = db.batch()
            val srcRef = shopRef(shop.id).collection("items").document(sourceItem.id)
            batch.update(
                srcRef,
                mapOf(
                    "quantity" to FieldValue.increment(-qtyToTransfer),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (existingTargetItem != null) {
                val tgtRef = shopRef(shop.id).collection("items").document(existingTargetItem.id)
                batch.update(
                    tgtRef,
                    mapOf(
                        "quantity" to FieldValue.increment(qtyToTransfer),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                val newRef = shopRef(shop.id).collection("items").document()
                val payload = mapOf(
                    "shopId" to shop.id,
                    "ownerId" to shop.ownerId,
                    "memberUids" to shop.memberUids,
                    "locationId" to targetLocation.id,
                    "locationName" to targetLocation.name,
                    "name" to sourceItem.name,
                    "brand" to sourceItem.brand,
                    "category" to sourceItem.category,
                    "quantity" to qtyToTransfer,
                    "costPrice" to sourceItem.costPrice,
                    "defaultSellingPrice" to sourceItem.defaultSellingPrice,
                    "lowStockThreshold" to sourceItem.lowStockThreshold,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                batch.set(newRef, payload)
            }

            appendActivityToBatch(
                batch, shop, actor, "STOCK_TRANSFER",
                "Transferred $qtyToTransfer × ${sourceItem.name}: ${sourceItem.locationName} -> ${targetLocation.name}",
                targetLocation.name, 0.0
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun recordSale(
        shop: Shop,
        item: InventoryItem,
        locationType: LocationType,
        quantity: Long,
        unitSellingPrice: Double,
        paymentMethod: PaymentMethod,
        customerNameOptional: String?,
        actor: StaffSession
    ): Result<Unit> {
        val path = "shops/${shop.id}/sales"
        return try {
            requireUserId()
            check(actor.canSell) { "Permission required: Record Sales" }
            require(quantity >= 1L) { "Quantity must be at least 1" }
            require(quantity <= item.quantity) { "Insufficient stock in ${item.locationName} (available: ${item.quantity})" }
            require(unitSellingPrice >= 0.0) { "Selling price must be non-negative" }

            val nowMillis = System.currentTimeMillis()
            val totalAmount = unitSellingPrice * quantity
            val profitAmount = (unitSellingPrice - item.costPrice) * quantity

            val batch = db.batch()
            val itemRef = shopRef(shop.id).collection("items").document(item.id)
            batch.update(
                itemRef,
                mapOf(
                    "quantity" to FieldValue.increment(-quantity),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val saleRef = shopRef(shop.id).collection("sales").document()
            var createdCreditId: String? = null
            val cleanCustomer = customerNameOptional?.trim()?.takeIf { it.isNotEmpty() }?.take(100)

            if (paymentMethod == PaymentMethod.CREDIT) {
                val creditRef = shopRef(shop.id).collection("credits").document()
                createdCreditId = creditRef.id
                val person = cleanCustomer ?: "Credit Customer"
                val creditPayload = mapOf(
                    "shopId" to shop.id,
                    "ownerId" to shop.ownerId,
                    "memberUids" to shop.memberUids,
                    "creditDirection" to CreditDirection.GIVEN.name,
                    "personName" to person,
                    "itemName" to item.name,
                    "quantity" to quantity,
                    "totalAmount" to totalAmount,
                    "paidAmount" to 0.0,
                    "status" to CreditStatus.NOT_PAID.name,
                    "notes" to "From sale in ${item.locationName}",
                    "saleId" to saleRef.id,
                    "workerId" to actor.actorId,
                    "workerName" to actor.actorName,
                    "creditEpochMillis" to nowMillis,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(creditRef, creditPayload)
            }

            val salePayload = mapOf(
                "shopId" to shop.id,
                "ownerId" to shop.ownerId,
                "memberUids" to shop.memberUids,
                "locationId" to item.locationId,
                "locationName" to item.locationName,
                "locationType" to locationType.name,
                "itemId" to item.id,
                "itemName" to item.name,
                "quantity" to quantity,
                "unitCostPrice" to item.costPrice,
                "unitSellingPrice" to unitSellingPrice,
                "totalAmount" to totalAmount,
                "profitAmount" to profitAmount,
                "paymentMethod" to paymentMethod.name,
                "customerName" to cleanCustomer,
                "creditId" to createdCreditId,
                "workerId" to actor.actorId,
                "workerName" to actor.actorName,
                "saleEpochMillis" to nowMillis,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            batch.set(saleRef, salePayload)

            val actionCode = if (paymentMethod == PaymentMethod.CASH) "SALE_CASH" else "SALE_CREDIT"
            val modeText = if (paymentMethod == PaymentMethod.CASH) "Cash" else "Credit"
            appendActivityToBatch(
                batch, shop, actor, actionCode,
                "Sold $quantity × ${item.name} from ${item.locationName} ($modeText)",
                item.locationName, totalAmount
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSale(shop: Shop, sale: SaleRecord, actor: StaffSession): Result<Unit> {
        val path = "shops/${shop.id}/sales/${sale.id}"
        return try {
            requireUserId()
            check(actor.canDelete) { "Permission required: Delete" }
            shopRef(shop.id).collection("sales").document(sale.id).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addCredit(
        shop: Shop,
        direction: CreditDirection,
        personName: String,
        itemName: String,
        quantity: Long,
        totalAmount: Double,
        paidAmount: Double,
        notes: String?,
        actor: StaffSession,
        creditEpochMillis: Long = System.currentTimeMillis()
    ): Result<Unit> {
        val path = "shops/${shop.id}/credits"
        return try {
            requireUserId()
            check(actor.canAddCredit) { "Permission required: Add Credit" }
            val cleanPerson = personName.trim()
            val cleanItem = itemName.trim()
            require(cleanPerson.isNotEmpty() && cleanPerson.length <= 100) { "Person name is required" }
            require(cleanItem.isNotEmpty() && cleanItem.length <= 120) { "Item name is required" }
            require(quantity >= 1L && totalAmount >= 0.0 && paidAmount in 0.0..totalAmount) {
                "Invalid credit amounts"
            }

            val status = when {
                paidAmount >= totalAmount && totalAmount > 0.0 -> CreditStatus.PAID
                paidAmount > 0.0 -> CreditStatus.PARTIAL
                else -> CreditStatus.NOT_PAID
            }

            val batch = db.batch()
            val creditRef = shopRef(shop.id).collection("credits").document()
            val payload = mapOf(
                "shopId" to shop.id,
                "ownerId" to shop.ownerId,
                "memberUids" to shop.memberUids,
                "creditDirection" to direction.name,
                "personName" to cleanPerson,
                "itemName" to cleanItem,
                "quantity" to quantity,
                "totalAmount" to totalAmount,
                "paidAmount" to paidAmount,
                "status" to status.name,
                "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                "workerId" to actor.actorId,
                "workerName" to actor.actorName,
                "creditEpochMillis" to creditEpochMillis.coerceAtLeast(1L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            batch.set(creditRef, payload)

            val label = if (direction == CreditDirection.GIVEN) "Credit Given to" else "Credit Received from"
            appendActivityToBatch(
                batch, shop, actor, "CREDIT_NEW",
                "$label $cleanPerson: $cleanItem ($quantity)",
                null, totalAmount
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordCreditPayment(
        shop: Shop,
        credit: CreditRecord,
        paymentAddAmount: Double,
        actor: StaffSession
    ): Result<Unit> {
        val path = "shops/${shop.id}/credits/${credit.id}"
        return try {
            requireUserId()
            check(actor.canRecordPayment) { "Permission required: Record Credit Payment" }
            require(paymentAddAmount > 0.0) { "Payment must be positive" }
            val newPaid = (credit.paidAmount + paymentAddAmount).coerceAtMost(credit.totalAmount)
            val newStatus = when {
                newPaid >= credit.totalAmount -> CreditStatus.PAID
                newPaid > 0.0 -> CreditStatus.PARTIAL
                else -> CreditStatus.NOT_PAID
            }
            val batch = db.batch()
            val creditRef = shopRef(shop.id).collection("credits").document(credit.id)
            batch.update(
                creditRef,
                mapOf(
                    "paidAmount" to newPaid,
                    "status" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            appendActivityToBatch(
                batch, shop, actor, "CREDIT_PAYMENT",
                "Recorded payment for ${credit.personName} (${credit.itemName})",
                null, paymentAddAmount
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addMoreToCredit(
        shop: Shop,
        credit: CreditRecord,
        addQuantity: Long,
        addAmount: Double,
        note: String?,
        actor: StaffSession
    ): Result<Unit> {
        val path = "shops/${shop.id}/credits/${credit.id}"
        return try {
            requireUserId()
            check(actor.canIncreaseCredit) { "Permission required: Increase Credit" }
            require(addQuantity >= 0L && addAmount > 0.0) { "Additional amount must be greater than zero" }
            val newQty = (credit.quantity + addQuantity).coerceAtLeast(1L)
            val newTotal = credit.totalAmount + addAmount
            val newStatus = when {
                credit.paidAmount >= newTotal && newTotal > 0.0 -> CreditStatus.PAID
                credit.paidAmount > 0.0 -> CreditStatus.PARTIAL
                else -> CreditStatus.NOT_PAID
            }
            val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
            val mergedNotes = when {
                cleanNote == null -> credit.notes
                credit.notes.isNullOrBlank() -> cleanNote.take(300)
                else -> "${credit.notes} | $cleanNote".take(300)
            }

            val updates = mutableMapOf<String, Any>(
                "quantity" to newQty,
                "totalAmount" to newTotal,
                "status" to newStatus.name,
                "creditEpochMillis" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (mergedNotes != null) {
                updates["notes"] = mergedNotes
            }

            val batch = db.batch()
            val creditRef = shopRef(shop.id).collection("credits").document(credit.id)
            batch.update(creditRef, updates)

            val dirText = if (credit.parsedDirection == CreditDirection.GIVEN) {
                "Added credit given to ${credit.personName}"
            } else {
                "Added credit received from ${credit.personName}"
            }
            val qtySuffix = if (addQuantity > 0L) " (+$addQuantity)" else ""
            appendActivityToBatch(
                batch, shop, actor, "CREDIT_ADD_MORE",
                "$dirText: ${credit.itemName}$qtySuffix",
                null, addAmount
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCredit(shop: Shop, credit: CreditRecord, actor: StaffSession): Result<Unit> {
        val path = "shops/${shop.id}/credits/${credit.id}"
        return try {
            requireUserId()
            check(actor.canDelete) { "Permission required: Delete" }
            shopRef(shop.id).collection("credits").document(credit.id).delete().await()
            logActivityStandalone(
                shop, actor, "CREDIT_DELETE",
                "Deleted credit record for ${credit.personName}",
                null, credit.totalAmount
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addWorker(
        shop: Shop,
        fullName: String,
        username: String,
        email: String?,
        password: String,
        roleTitle: String,
        phone: String?,
        actor: StaffSession
    ): Result<String> {
        val path = "shops/${shop.id}/workers"
        return try {
            val uid = requireUserId()
            check(shop.ownerId == uid && actor.isAdminSession) { "Only Admin can create worker accounts" }
            val cleanName = fullName.trim()
            val cleanEmail = email?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.take(120)
            val cleanUser = username.trim()
                .ifBlank { cleanEmail?.substringBefore('@') ?: cleanName.lowercase().replace(" ", "_") }
                .take(60)
            require(cleanName.isNotEmpty() && cleanName.length <= 80) { "Worker name required" }
            require(cleanUser.isNotEmpty() && cleanUser.length <= 60) { "Username required" }
            require(password.length >= 4) { "Password must be at least 4 characters" }

            val hash = SecurityUtils.sha256(password)
            val workerRef = shopRef(shop.id).collection("workers").document()
            val inviteCode = SecurityUtils.generateInviteCode(8)
            val inviteRef = db.collection("invites").document(inviteCode)

            val batch = db.batch()
            val workerPayload = mapOf(
                "shopId" to shop.id,
                "ownerId" to shop.ownerId,
                "memberUids" to shop.memberUids,
                "fullName" to cleanName,
                "username" to cleanUser,
                "email" to cleanEmail,
                "passcodeHash" to hash,
                "roleTitle" to roleTitle.trim().ifBlank { "Sales Staff" }.take(60),
                "phone" to phone?.trim()?.takeIf { it.isNotEmpty() }?.take(40),
                "accountStatus" to AccountStatus.ACTIVE.name,
                "canSell" to true,
                "canAddStock" to false,
                "canEditStock" to false,
                "canAddCredit" to false,
                "canIncreaseCredit" to false,
                "canRecordPayment" to false,
                "canDelete" to false,
                "canViewReports" to false,
                "canEditProfile" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            batch.set(workerRef, workerPayload)

            val cleanShopName = shop.name.trim().ifBlank { "ShopLedger" }.take(80)
            val invitePayload = mapOf(
                "shopId" to shop.id,
                "shopName" to cleanShopName,
                "ownerId" to shop.ownerId,
                "workerId" to workerRef.id,
                "workerUsername" to cleanUser,
                "workerEmail" to cleanEmail,
                "passcodeHash" to hash,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            batch.set(inviteRef, invitePayload)

            if (cleanEmail != null) {
                val emailInviteRef = db.collection("invites").document(emailInviteDocId(cleanEmail))
                val existingEmailInvite = try {
                    emailInviteRef.get().await()
                } catch (_: Exception) {
                    null
                }
                if (existingEmailInvite == null || !existingEmailInvite.exists()) {
                    batch.set(emailInviteRef, invitePayload)
                } else if (existingEmailInvite.getString("ownerId") == uid) {
                    batch.update(
                        emailInviteRef,
                        mapOf(
                            "shopId" to shop.id,
                            "shopName" to cleanShopName,
                            "workerId" to workerRef.id,
                            "workerUsername" to cleanUser,
                            "workerEmail" to cleanEmail,
                            "passcodeHash" to hash,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            appendActivityToBatch(
                batch, shop, actor, "TEAM",
                "Created worker account: $cleanName (@$cleanUser)",
                null, 0.0
            )
            batch.commit().await()
            Result.success(inviteCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleWorkerStatus(
        shop: Shop,
        worker: WorkerAccount,
        actor: StaffSession
    ): Result<Unit> {
        val path = "shops/${shop.id}/workers/${worker.id}"
        return try {
            val uid = requireUserId()
            check(shop.ownerId == uid && actor.isAdminSession) { "Only Admin can update worker accounts" }
            val next = if (worker.parsedStatus == AccountStatus.ACTIVE) AccountStatus.INACTIVE.name else AccountStatus.ACTIVE.name
            shopRef(shop.id).collection("workers").document(worker.id).update(
                mapOf("accountStatus" to next, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateWorkerPermissions(
        shop: Shop,
        worker: WorkerAccount,
        updated: WorkerAccount,
        actor: StaffSession
    ): Result<Unit> {
        val path = "shops/${shop.id}/workers/${worker.id}"
        return try {
            val uid = requireUserId()
            check(shop.ownerId == uid && actor.isAdminSession) { "Only Admin can update worker permissions" }
            shopRef(shop.id).collection("workers").document(worker.id).update(
                mapOf(
                    "accountStatus" to updated.accountStatus,
                    "canSell" to updated.canSell,
                    "canAddStock" to updated.canAddStock,
                    "canEditStock" to updated.canEditStock,
                    "canAddCredit" to updated.canAddCredit,
                    "canIncreaseCredit" to updated.canIncreaseCredit,
                    "canRecordPayment" to updated.canRecordPayment,
                    "canDelete" to updated.canDelete,
                    "canViewReports" to updated.canViewReports,
                    "canEditProfile" to updated.canEditProfile,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOwnWorkerProfile(
        shop: Shop,
        worker: WorkerAccount,
        fullName: String,
        username: String,
        email: String?,
        phone: String?,
        newPassword: String?,
        actor: StaffSession
    ): Result<Unit> {
        val path = "shops/${shop.id}/workers/${worker.id}"
        return try {
            requireUserId()
            check(actor.canEditProfile) { "Permission required: Edit Profile Settings" }
            val cleanName = fullName.trim().ifBlank { worker.fullName }.take(80)
            val cleanUser = username.trim().ifBlank { worker.username }.take(60)
            val cleanEmail = email?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.take(120)
            val cleanPhone = phone?.trim()?.takeIf { it.isNotEmpty() }?.take(40)
            val newHash = newPassword?.takeIf { it.isNotEmpty() }?.let { pw ->
                require(pw.length >= 4) { "Password must be at least 4 characters" }
                SecurityUtils.sha256(pw)
            } ?: worker.passcodeHash

            val updates = mutableMapOf<String, Any>(
                "fullName" to cleanName,
                "username" to cleanUser,
                "passcodeHash" to newHash,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanEmail != null) {
                updates["email"] = cleanEmail
            } else if (worker.email != null) {
                updates["email"] = FieldValue.delete()
            }
            if (cleanPhone != null) {
                updates["phone"] = cleanPhone
            } else if (worker.phone != null) {
                updates["phone"] = FieldValue.delete()
            }

            val batch = db.batch()
            batch.update(shopRef(shop.id).collection("workers").document(worker.id), updates)
            appendActivityToBatch(
                batch, shop, actor, "PROFILE_UPDATE",
                "$cleanName updated account profile (@$cleanUser)",
                null, 0.0
            )
            batch.commit().await()

            val oldEmail = worker.email?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            if (oldEmail != null) {
                try {
                    val invUpdates = mutableMapOf<String, Any>(
                        "workerUsername" to cleanUser,
                        "passcodeHash" to newHash,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (cleanEmail != null) invUpdates["workerEmail"] = cleanEmail
                    db.collection("invites").document(emailInviteDocId(oldEmail)).update(invUpdates).await()
                } catch (_: Exception) {
                    // Ignore if email invite doc doesn't exist
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteWorker(shop: Shop, worker: WorkerAccount, actor: StaffSession): Result<Unit> {
        val path = "shops/${shop.id}/workers/${worker.id}"
        return try {
            val uid = requireUserId()
            check(shop.ownerId == uid && actor.isAdminSession) { "Only Admin can delete worker accounts" }
            shopRef(shop.id).collection("workers").document(worker.id).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun generateWorkerInvite(shop: Shop, worker: WorkerAccount, actor: StaffSession): Result<String> {
        val code = SecurityUtils.generateInviteCode(8)
        var activeOp = OperationType.CREATE
        var activePath = "invites/$code"
        return try {
            val uid = requireUserId()
            check(shop.ownerId == uid && actor.isAdminSession) { "Only Admin can create invite codes" }
            val cleanShopName = shop.name.trim().ifBlank { "ShopLedger" }.take(80)
            val cleanUser = worker.username.trim().ifBlank { worker.fullName.trim().ifBlank { "staff" } }.take(60)
            val cleanEmail = worker.email?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.take(120)
            require(worker.passcodeHash.isNotBlank()) { "Worker password must be set before generating an invite" }

            val createPayload = mapOf(
                "shopId" to shop.id,
                "shopName" to cleanShopName,
                "ownerId" to shop.ownerId,
                "workerId" to worker.id,
                "workerUsername" to cleanUser,
                "workerEmail" to cleanEmail,
                "passcodeHash" to worker.passcodeHash,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            db.collection("invites").document(code).set(createPayload).await()

            if (cleanEmail != null) {
                val emailInviteRef = db.collection("invites").document(emailInviteDocId(cleanEmail))
                val existingSnap = try {
                    emailInviteRef.get().await()
                } catch (_: Exception) {
                    null
                }
                if (existingSnap == null || !existingSnap.exists()) {
                    activeOp = OperationType.CREATE
                    activePath = "invites/${emailInviteRef.id}"
                    emailInviteRef.set(createPayload).await()
                } else if (existingSnap.getString("ownerId") == uid) {
                    activeOp = OperationType.UPDATE
                    activePath = "invites/${emailInviteRef.id}"
                    emailInviteRef.update(
                        mapOf(
                            "shopId" to shop.id,
                            "shopName" to cleanShopName,
                            "workerId" to worker.id,
                            "workerUsername" to cleanUser,
                            "workerEmail" to cleanEmail,
                            "passcodeHash" to worker.passcodeHash,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, activeOp, activePath)
            Result.failure(e)
        }
    }

    suspend fun assignTask(
        shop: Shop,
        title: String,
        description: String?,
        worker: WorkerAccount,
        priority: TaskPriority,
        dueEpochMillis: Long,
        actor: StaffSession
    ): Result<Unit> {
        val path = "shops/${shop.id}/tasks"
        return try {
            val uid = requireUserId()
            check(shop.ownerId == uid && actor.isAdminSession) { "Only Admin can assign tasks" }
            val cleanTitle = title.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 120) { "Task title required" }

            val batch = db.batch()
            val taskRef = shopRef(shop.id).collection("tasks").document()
            val payload = mapOf(
                "shopId" to shop.id,
                "ownerId" to shop.ownerId,
                "memberUids" to shop.memberUids,
                "title" to cleanTitle,
                "description" to description?.trim()?.takeIf { it.isNotEmpty() }?.take(400),
                "assignedWorkerId" to worker.id,
                "assignedWorkerName" to worker.fullName,
                "priority" to priority.name,
                "status" to TaskStatus.PENDING.name,
                "dueEpochMillis" to dueEpochMillis,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            batch.set(taskRef, payload)

            appendActivityToBatch(
                batch, shop, actor, "TASK_ASSIGN",
                "Assigned task '$cleanTitle' to ${worker.fullName}",
                null, 0.0
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTaskStatus(
        shop: Shop,
        task: WorkerTask,
        newStatus: TaskStatus,
        actor: StaffSession
    ): Result<Unit> {
        val path = "shops/${shop.id}/tasks/${task.id}"
        return try {
            requireUserId()
            val batch = db.batch()
            val taskRef = shopRef(shop.id).collection("tasks").document(task.id)
            batch.update(
                taskRef,
                mapOf(
                    "status" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            appendActivityToBatch(
                batch, shop, actor, "TASK_UPDATE",
                "Task '${task.title}' -> ${newStatus.name}",
                null, 0.0
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(shop: Shop, task: WorkerTask, actor: StaffSession): Result<Unit> {
        val path = "shops/${shop.id}/tasks/${task.id}"
        return try {
            val uid = requireUserId()
            check(shop.ownerId == uid && actor.isAdminSession) { "Only Admin can delete tasks" }
            shopRef(shop.id).collection("tasks").document(task.id).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clockIn(shop: Shop, note: String?, actor: StaffSession): Result<Unit> {
        val path = "shops/${shop.id}/attendance"
        return try {
            requireUserId()
            val now = System.currentTimeMillis()
            val dateKey = EthiopianCalendar.fromMillis(now).toKey()
            val batch = db.batch()
            val attRef = shopRef(shop.id).collection("attendance").document()
            val payload = mapOf(
                "shopId" to shop.id,
                "ownerId" to shop.ownerId,
                "memberUids" to shop.memberUids,
                "workerId" to actor.actorId,
                "workerName" to actor.actorName,
                "dateKey" to dateKey,
                "checkInMillis" to now,
                "checkOutMillis" to 0L,
                "status" to AttendanceStatus.CLOCKED_IN.name,
                "note" to note?.trim()?.takeIf { it.isNotEmpty() }?.take(200),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            batch.set(attRef, payload)
            appendActivityToBatch(
                batch, shop, actor, "ATTENDANCE",
                "${actor.actorName} clocked in",
                null, 0.0
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clockOut(shop: Shop, record: AttendanceRecord, actor: StaffSession): Result<Unit> {
        val path = "shops/${shop.id}/attendance/${record.id}"
        return try {
            requireUserId()
            val now = System.currentTimeMillis()
            val batch = db.batch()
            val attRef = shopRef(shop.id).collection("attendance").document(record.id)
            batch.update(
                attRef,
                mapOf(
                    "checkOutMillis" to now,
                    "status" to AttendanceStatus.CLOCKED_OUT.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            appendActivityToBatch(
                batch, shop, actor, "ATTENDANCE",
                "${record.workerName} clocked out",
                null, 0.0
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun appendActivityToBatch(
        batch: com.google.firebase.firestore.WriteBatch,
        shop: Shop,
        actor: StaffSession,
        actionType: String,
        summary: String,
        locationName: String?,
        amount: Double
    ) {
        val actRef = shopRef(shop.id).collection("activities").document()
        val payload = mapOf(
            "shopId" to shop.id,
            "ownerId" to shop.ownerId,
            "memberUids" to shop.memberUids,
            "actorId" to actor.actorId,
            "actorName" to actor.actorName,
            "actionType" to actionType,
            "summary" to summary.take(300),
            "locationName" to locationName?.take(80),
            "amount" to amount,
            "eventEpochMillis" to System.currentTimeMillis(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>
        batch.set(actRef, payload)
    }

    suspend fun resetAllShopData(
        shop: Shop,
        includeWorkers: Boolean,
        actor: StaffSession
    ): Result<Unit> {
        val path = "shops/${shop.id}"
        return try {
            val uid = requireUserId()
            check(shop.ownerId == uid && actor.isAdminSession) { "Only Admin can reset shop data" }

            val colsToClear = mutableListOf(
                "sales", "credits", "items", "tasks", "attendance", "activities"
            )
            if (includeWorkers) {
                colsToClear.add("workers")
            }

            val refsToDelete = mutableListOf<com.google.firebase.firestore.DocumentReference>()
            for (col in colsToClear) {
                val snap = shopRef(shop.id).collection(col).get().await()
                snap.documents.forEach { refsToDelete.add(it.reference) }
            }

            val locSnap = shopRef(shop.id).collection("locations").get().await()
            var hasMainShop = false
            for (doc in locSnap.documents) {
                if (doc.id == "loc_main_shop") {
                    hasMainShop = true
                } else {
                    refsToDelete.add(doc.reference)
                }
            }

            for (chunk in refsToDelete.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }

            if (!hasMainShop || includeWorkers) {
                val batch = db.batch()
                if (!hasMainShop) {
                    val memberList = if (includeWorkers) listOf(uid) else shop.memberUids
                    batch.set(
                        shopRef(shop.id).collection("locations").document("loc_main_shop"),
                        mapOf(
                            "shopId" to shop.id,
                            "ownerId" to uid,
                            "memberUids" to memberList,
                            "name" to "Main Shop",
                            "locationType" to LocationType.SHOP.name,
                            "description" to "Primary retail shop counter",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (includeWorkers) {
                    batch.update(
                        shopRef(shop.id),
                        mapOf(
                            "memberUids" to listOf(uid),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun syncMemberUidsAcrossShop(shop: Shop) {
        val uid = auth.currentUser?.uid ?: return
        if (shop.ownerId != uid || shop.memberUids.size <= 1) return
        val subcollections = listOf(
            "locations", "items", "sales", "credits",
            "workers", "tasks", "attendance", "activities"
        )
        try {
            var batch = db.batch()
            var pendingUpdates = 0
            for (col in subcollections) {
                val snap = shopRef(shop.id).collection(col)
                    .whereArrayContains("memberUids", uid)
                    .get()
                    .await()
                for (doc in snap.documents) {
                    val docMembers = (doc.get("memberUids") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                    if (!docMembers.containsAll(shop.memberUids)) {
                        batch.update(
                            doc.reference,
                            mapOf(
                                "memberUids" to shop.memberUids,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        pendingUpdates++
                        if (pendingUpdates >= 400) {
                            batch.commit().await()
                            batch = db.batch()
                            pendingUpdates = 0
                        }
                    }
                }
            }
            if (pendingUpdates > 0) {
                batch.commit().await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "shops/${shop.id}")
        }
    }

    private suspend fun logActivityStandalone(
        shop: Shop,
        actor: StaffSession,
        actionType: String,
        summary: String,
        locationName: String?,
        amount: Double
    ) {
        try {
            val batch = db.batch()
            appendActivityToBatch(batch, shop, actor, actionType, summary, locationName, amount)
            batch.commit().await()
        } catch (_: Exception) {
            // Best-effort log after primary operation succeeded
        }
    }
}
