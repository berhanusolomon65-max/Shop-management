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

    fun observeActivities(shopId: String, ownerId: String, currentUid: String): Flow<List<ActivityLog>> {
        val uid = requireUserId()
        val path = "shops/$shopId/activities"
        val query = if (ownerId == currentUid) {
            shopRef(shopId).collection("activities").whereEqualTo("ownerId", ownerId)
        } else {
            shopRef(shopId).collection("activities").whereArrayContains("adminUids", currentUid)
        }
        return query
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
            val authEmail = auth.currentUser?.email?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.take(120)
            val batch = db.batch()
            batch.set(
                shopRef(shopId),
                mapOf(
                    "ownerId" to uid,
                    "memberUids" to listOf(uid),
                    "adminUids" to listOf(uid),
                    "adminEmails" to listOfNotNull(authEmail),
                    "name" to shopTitle,
                    "adminPinHash" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val userRef = db.collection("users").document(uid)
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

    suspend fun tryJoinEmailInviteIfMatches(
        emailRaw: String,
        passwordRaw: String,
        displayName: String
    ): JoinShopResult? {
        val cleanEmail = emailRaw.trim().lowercase()
        if (!cleanEmail.contains("@") || passwordRaw.isBlank()) return null
        val lookupCode = emailInviteDocId(cleanEmail)
        return try {
            requireUserId()
            val inviteSnap = db.collection("invites").document(lookupCode).get().await()
            if (!inviteSnap.exists()) return null
            val invite = inviteSnap.toObject(ShopInvite::class.java) ?: return null
            if (invite.passcodeHash != SecurityUtils.sha256(passwordRaw)) return null
            joinShopWithInvite("", cleanEmail, passwordRaw, displayName).getOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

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

            val shopUpdates = mutableMapOf<String, Any>(
                "memberUids" to FieldValue.arrayUnion(uid),
                "lastInviteCode" to lookupCode,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (invite.hasAdminAccess) {
                shopUpdates["adminUids"] = FieldValue.arrayUnion(uid)
            }
            shopRef(invite.shopId).update(shopUpdates).await()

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
                trimmed, 0.0,
                targetCollection = "locations",
                targetId = locRef.id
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
                location.name, quantity * costPrice,
                targetCollection = "items",
                targetId = itemRef.id,
                itemId = itemRef.id,
                quantityDelta = quantity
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
                item.locationName, 0.0,
                targetCollection = "items",
                targetId = item.id,
                itemId = item.id,
                quantityDelta = quantity - item.quantity,
                previousQuantity = item.quantity,
                previousCostPrice = item.costPrice,
                previousSellingPrice = item.defaultSellingPrice,
                previousName = item.name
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

            val targetDocId: String
            if (existingTargetItem != null) {
                targetDocId = existingTargetItem.id
                val tgtRef = shopRef(shop.id).collection("items").document(targetDocId)
                batch.update(
                    tgtRef,
                    mapOf(
                        "quantity" to FieldValue.increment(qtyToTransfer),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                val newRef = shopRef(shop.id).collection("items").document()
                targetDocId = newRef.id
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
                targetLocation.name, 0.0,
                targetCollection = "items",
                targetId = sourceItem.id,
                secondaryId = targetDocId,
                itemId = sourceItem.id,
                quantityDelta = qtyToTransfer,
                secondaryExisted = (existingTargetItem != null)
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
                item.locationName, totalAmount,
                targetCollection = "sales",
                targetId = saleRef.id,
                secondaryId = createdCreditId,
                itemId = item.id,
                quantityDelta = quantity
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
                null, totalAmount,
                targetCollection = "credits",
                targetId = creditRef.id,
                quantityDelta = quantity,
                amountDelta = totalAmount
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
            val actualAdded = (newPaid - credit.paidAmount).coerceAtLeast(0.0)
            appendActivityToBatch(
                batch, shop, actor, "CREDIT_PAYMENT",
                "Recorded payment for ${credit.personName} (${credit.itemName})",
                null, paymentAddAmount,
                targetCollection = "credits",
                targetId = credit.id,
                amountDelta = actualAdded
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
                null, addAmount,
                targetCollection = "credits",
                targetId = credit.id,
                quantityDelta = addQuantity,
                amountDelta = addAmount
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
        actor: StaffSession,
        grantAdmin: Boolean = false
    ): Result<String> {
        val path = "shops/${shop.id}/workers"
        return try {
            val uid = requireUserId()
            check(uid in shop.effectiveAdminUids && actor.isAdminSession) { "Only Admin can create worker accounts" }
            if (grantAdmin) {
                check(shop.ownerId == uid) { "Only the primary Shop Owner can grant Admin privilege" }
            }

            val cleanEmail = email?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.take(120)
            val cleanPhone = phone?.trim()?.takeIf { it.isNotEmpty() }?.take(40)
            val derivedName = fullName.trim()
                .ifBlank { cleanEmail?.substringBefore('@') ?: "" }
                .ifBlank { username.trim() }
                .ifBlank { cleanPhone ?: "" }
                .take(80)
            require(derivedName.isNotEmpty()) { "Worker name or email is required" }

            val rawUserCandidate = username.trim()
                .ifBlank { cleanEmail?.substringBefore('@') ?: derivedName.lowercase().replace(Regex("[^a-z0-9._-]"), "") }
                .lowercase()
                .replace(Regex("\\s+"), "_")
                .replace(Regex("[^a-z0-9._-]"), "")
            val cleanUser = rawUserCandidate
                .ifBlank { "staff_${SecurityUtils.generateInviteCode(5).lowercase()}" }
                .take(60)
            require(password.length >= 4) { "Password must be at least 4 characters" }

            val hash = SecurityUtils.sha256(password)
            val workerRef = shopRef(shop.id).collection("workers").document()
            val inviteCode = SecurityUtils.generateInviteCode(8)
            val inviteRef = db.collection("invites").document(inviteCode)

            val existingEmailInvite = if (cleanEmail != null) {
                try {
                    db.collection("invites").document(emailInviteDocId(cleanEmail)).get().await()
                } catch (_: Exception) {
                    null
                }
            } else null

            val effectiveRole = roleTitle.trim().ifBlank { if (grantAdmin) "Admin" else "Sales Staff" }.take(60)
            val batch = db.batch()
            val workerPayload = mapOf(
                "shopId" to shop.id,
                "ownerId" to shop.ownerId,
                "memberUids" to shop.memberUids,
                "fullName" to derivedName,
                "username" to cleanUser,
                "email" to cleanEmail,
                "passcodeHash" to hash,
                "roleTitle" to effectiveRole,
                "phone" to cleanPhone,
                "accountStatus" to AccountStatus.ACTIVE.name,
                "canSell" to true,
                "canAddStock" to grantAdmin,
                "canEditStock" to grantAdmin,
                "canAddCredit" to grantAdmin,
                "canIncreaseCredit" to grantAdmin,
                "canRecordPayment" to grantAdmin,
                "canDelete" to grantAdmin,
                "canViewReports" to grantAdmin,
                "canEditProfile" to grantAdmin,
                "hasAdminAccess" to grantAdmin,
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
                "hasAdminAccess" to grantAdmin,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            batch.set(inviteRef, invitePayload)

            if (cleanEmail != null) {
                val emailInviteRef = db.collection("invites").document(emailInviteDocId(cleanEmail))
                if (existingEmailInvite != null && !existingEmailInvite.exists()) {
                    batch.set(emailInviteRef, invitePayload)
                } else if (existingEmailInvite != null && existingEmailInvite.getString("ownerId") == shop.ownerId) {
                    val existingIsAdmin = existingEmailInvite.getBoolean("hasAdminAccess") == true
                    val inviteUpdates = mutableMapOf<String, Any>(
                        "shopId" to shop.id,
                        "shopName" to cleanShopName,
                        "workerId" to workerRef.id,
                        "workerUsername" to cleanUser,
                        "workerEmail" to cleanEmail,
                        "passcodeHash" to hash,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (shop.ownerId == uid) {
                        inviteUpdates["hasAdminAccess"] = grantAdmin
                    } else if (existingIsAdmin) {
                        // Co-admin cannot overwrite an existing admin email invite
                        inviteUpdates.clear()
                    }
                    if (inviteUpdates.isNotEmpty()) {
                        batch.update(emailInviteRef, inviteUpdates)
                    }
                }
            }

            if (grantAdmin && cleanEmail != null) {
                batch.update(
                    shopRef(shop.id),
                    mapOf(
                        "adminEmails" to FieldValue.arrayUnion(cleanEmail),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            appendActivityToBatch(
                batch, shop, actor, "TEAM",
                if (grantAdmin) "Created Co-Admin account: $derivedName (@$cleanUser)"
                else "Created worker account: $derivedName (@$cleanUser)",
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
            check(uid in shop.effectiveAdminUids && actor.isAdminSession) { "Only Admin can update worker accounts" }
            if (worker.hasAdminAccess) {
                check(shop.ownerId == uid) { "Only primary Shop Owner can modify a Co-Admin account" }
            }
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
            check(uid in shop.effectiveAdminUids && actor.isAdminSession) { "Only Admin can update worker permissions" }
            if (worker.hasAdminAccess || updated.hasAdminAccess) {
                check(shop.ownerId == uid) { "Only primary Shop Owner can modify Admin privileges" }
            }
            val updates = mutableMapOf<String, Any>(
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
            if (shop.ownerId == uid) {
                updates["hasAdminAccess"] = updated.hasAdminAccess
            }
            shopRef(shop.id).collection("workers").document(worker.id).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setWorkerAdminAccess(
        shop: Shop,
        worker: WorkerAccount,
        enableAdmin: Boolean,
        actor: StaffSession
    ): Result<Unit> {
        val path = "shops/${shop.id}/workers/${worker.id}"
        return try {
            val uid = requireUserId()
            check(shop.ownerId == uid && actor is StaffSession.Admin) {
                "Only primary Shop Owner can grant or revoke Admin privilege"
            }

            val workerUpdates = mutableMapOf<String, Any>(
                "hasAdminAccess" to enableAdmin,
                "roleTitle" to if (enableAdmin) "Admin" else if (worker.roleTitle == "Admin") "Sales Staff" else worker.roleTitle,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (enableAdmin) {
                workerUpdates["accountStatus"] = AccountStatus.ACTIVE.name
                workerUpdates["canSell"] = true
                workerUpdates["canAddStock"] = true
                workerUpdates["canEditStock"] = true
                workerUpdates["canAddCredit"] = true
                workerUpdates["canIncreaseCredit"] = true
                workerUpdates["canRecordPayment"] = true
                workerUpdates["canDelete"] = true
                workerUpdates["canViewReports"] = true
                workerUpdates["canEditProfile"] = true
            }

            val cleanEmail = worker.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
            val linkedUid = worker.linkedUid?.trim()?.takeIf { it.isNotBlank() && it != shop.ownerId }

            val emailInviteRef = cleanEmail?.let { db.collection("invites").document(emailInviteDocId(it)) }
            val existingEmailInvite = if (emailInviteRef != null) {
                try {
                    emailInviteRef.get().await()
                } catch (_: Exception) {
                    null
                }
            } else null

            val batch = db.batch()
            batch.update(shopRef(shop.id).collection("workers").document(worker.id), workerUpdates)

            val shopUpdates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (enableAdmin) {
                if (cleanEmail != null) shopUpdates["adminEmails"] = FieldValue.arrayUnion(cleanEmail)
                if (linkedUid != null) shopUpdates["adminUids"] = FieldValue.arrayUnion(linkedUid)
            } else {
                if (cleanEmail != null) shopUpdates["adminEmails"] = FieldValue.arrayRemove(cleanEmail)
                if (linkedUid != null) shopUpdates["adminUids"] = FieldValue.arrayRemove(linkedUid)
            }
            if (shopUpdates.size > 1) {
                batch.update(shopRef(shop.id), shopUpdates)
            }

            if (emailInviteRef != null && existingEmailInvite != null && existingEmailInvite.exists() &&
                existingEmailInvite.getString("ownerId") == shop.ownerId
            ) {
                batch.update(
                    emailInviteRef,
                    mapOf(
                        "hasAdminAccess" to enableAdmin,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            appendActivityToBatch(
                batch, shop, actor, "TEAM",
                if (enableAdmin) "Granted Admin privilege to ${worker.fullName}"
                else "Removed Admin privilege from ${worker.fullName}",
                null, 0.0
            )
            batch.commit().await()

            if (enableAdmin && linkedUid != null) {
                val updatedShop = shop.copy(adminUids = (shop.effectiveAdminUids + linkedUid).distinct())
                syncMemberUidsAcrossShop(updatedShop)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun grantAdminByEmail(
        shop: Shop,
        emailRaw: String,
        fullNameOpt: String?,
        passwordOpt: String?,
        existingWorkers: List<WorkerAccount>,
        actor: StaffSession
    ): Result<String> {
        val path = "shops/${shop.id}/workers"
        return try {
            val uid = requireUserId()
            check(shop.ownerId == uid && actor is StaffSession.Admin) {
                "Only primary Shop Owner can add Co-Admin accounts"
            }
            val cleanEmail = emailRaw.trim().lowercase().take(120)
            require(cleanEmail.isNotBlank() && cleanEmail.contains("@")) {
                "Enter a valid email address"
            }

            val existing = existingWorkers.firstOrNull {
                it.email?.trim()?.equals(cleanEmail, ignoreCase = true) == true ||
                    it.username.equals(cleanEmail.substringBefore('@'), ignoreCase = true)
            }
            if (existing != null) {
                if (!passwordOpt.isNullOrBlank()) {
                    require(passwordOpt.length >= 4) { "Password must be at least 4 characters" }
                    val newHash = SecurityUtils.sha256(passwordOpt)
                    shopRef(shop.id).collection("workers").document(existing.id).update(
                        mapOf(
                            "email" to cleanEmail,
                            "passcodeHash" to newHash,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                setWorkerAdminAccess(shop, existing.copy(email = cleanEmail), true, actor).getOrThrow()
                val code = generateWorkerInvite(shop, existing.copy(email = cleanEmail, hasAdminAccess = true), actor)
                    .getOrElse { "" }
                return Result.success(code)
            }

            val pass = passwordOpt?.takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("Password (min 4 chars) is required for a new Admin email")
            require(pass.length >= 4) { "Password must be at least 4 characters" }
            val cleanName = fullNameOpt?.trim()?.takeIf { it.isNotBlank() } ?: cleanEmail.substringBefore('@')
            addWorker(
                shop = shop,
                fullName = cleanName,
                username = cleanEmail.substringBefore('@'),
                email = cleanEmail,
                password = pass,
                roleTitle = "Admin",
                phone = null,
                actor = actor,
                grantAdmin = true
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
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
            check(uid in shop.effectiveAdminUids && actor.isAdminSession) { "Only Admin can delete worker accounts" }
            if (worker.hasAdminAccess) {
                check(shop.ownerId == uid) { "Only primary Shop Owner can remove a Co-Admin account" }
            }
            val batch = db.batch()
            batch.delete(shopRef(shop.id).collection("workers").document(worker.id))
            if (shop.ownerId == uid) {
                val cleanEmail = worker.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
                val linkedUid = worker.linkedUid?.trim()?.takeIf { it.isNotBlank() && it != shop.ownerId }
                val shopUpdates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                if (cleanEmail != null) shopUpdates["adminEmails"] = FieldValue.arrayRemove(cleanEmail)
                if (linkedUid != null) shopUpdates["adminUids"] = FieldValue.arrayRemove(linkedUid)
                if (shopUpdates.size > 1) {
                    batch.update(shopRef(shop.id), shopUpdates)
                }
            }
            batch.commit().await()

            val cleanEmail = worker.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
            if (cleanEmail != null) {
                try {
                    val emailInviteRef = db.collection("invites").document(emailInviteDocId(cleanEmail))
                    val snap = emailInviteRef.get().await()
                    if (snap.exists() && snap.getString("shopId") == shop.id) {
                        emailInviteRef.delete().await()
                    }
                } catch (_: Exception) {
                    // Best-effort cleanup
                }
            }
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
            check(uid in shop.effectiveAdminUids && actor.isAdminSession) { "Only Admin can create invite codes" }
            if (worker.hasAdminAccess) {
                check(shop.ownerId == uid) { "Only primary Shop Owner can share Co-Admin invites" }
            }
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
                "hasAdminAccess" to worker.hasAdminAccess,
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
                if (existingSnap != null && !existingSnap.exists()) {
                    activeOp = OperationType.CREATE
                    activePath = "invites/${emailInviteRef.id}"
                    emailInviteRef.set(createPayload).await()
                } else if (existingSnap != null && existingSnap.getString("ownerId") == shop.ownerId) {
                    val invUpdates = mutableMapOf<String, Any>(
                        "shopId" to shop.id,
                        "shopName" to cleanShopName,
                        "workerId" to worker.id,
                        "workerUsername" to cleanUser,
                        "workerEmail" to cleanEmail,
                        "passcodeHash" to worker.passcodeHash,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (shop.ownerId == uid) {
                        invUpdates["hasAdminAccess"] = worker.hasAdminAccess
                    }
                    activeOp = OperationType.UPDATE
                    activePath = "invites/${emailInviteRef.id}"
                    emailInviteRef.update(invUpdates).await()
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

    suspend fun reviewActivity(
        shop: Shop,
        activity: ActivityLog,
        accept: Boolean,
        actor: StaffSession
    ): Result<Unit> {
        val path = "shops/${shop.id}/activities/${activity.id}"
        return try {
            val uid = requireUserId()
            check(uid in shop.effectiveAdminUids && actor.isAdminSession) {
                "Only Admin can accept or disaccept activities"
            }

            val actRef = shopRef(shop.id).collection("activities").document(activity.id)
            val reviewerName = actor.actorName.trim().ifBlank { "Admin" }.take(80)
            val reviewedMillis = System.currentTimeMillis()
            val newStatus = if (accept) ApprovalStatus.ACCEPTED.name else ApprovalStatus.DISACCEPTED.name

            db.runTransaction { transaction ->
                // 1. ALL reads MUST happen before any writes
                val actSnap = transaction.get(actRef)
                if (!actSnap.exists()) {
                    throw IllegalStateException("Notification record no longer exists")
                }
                val currentStatus = actSnap.getString("approvalStatus") ?: ApprovalStatus.ACCEPTED.name
                if (currentStatus != ApprovalStatus.PENDING.name) {
                    throw IllegalStateException("Already reviewed ($currentStatus)")
                }

                val targetCollection = actSnap.getString("targetCollection") ?: activity.targetCollection
                val targetId = actSnap.getString("targetId") ?: activity.targetId
                val secondaryId = actSnap.getString("secondaryId") ?: activity.secondaryId
                val itemId = actSnap.getString("itemId") ?: activity.itemId

                val targetRef = if (!accept && !targetCollection.isNullOrBlank() && !targetId.isNullOrBlank()) {
                    shopRef(shop.id).collection(targetCollection).document(targetId)
                } else null

                val itemRef = if (!accept && !itemId.isNullOrBlank()) {
                    shopRef(shop.id).collection("items").document(itemId)
                } else null

                val secondaryCollection = when (activity.actionType) {
                    "SALE_CREDIT" -> "credits"
                    "STOCK_TRANSFER" -> "items"
                    else -> null
                }
                val secondaryRef = if (!accept && secondaryCollection != null && !secondaryId.isNullOrBlank()) {
                    shopRef(shop.id).collection(secondaryCollection).document(secondaryId)
                } else null

                val targetSnap = if (targetRef != null && targetRef.path != itemRef?.path) {
                    transaction.get(targetRef)
                } else null
                val itemSnap = if (itemRef != null) transaction.get(itemRef) else null
                val secondarySnap = if (secondaryRef != null) transaction.get(secondaryRef) else null

                // 2. Perform revert writes if Disaccepting
                if (!accept) {
                    val qtyDelta = actSnap.getLong("quantityDelta") ?: activity.quantityDelta ?: 0L
                    val amtDelta = actSnap.getDouble("amountDelta") ?: activity.amountDelta ?: 0.0

                    when (activity.actionType) {
                        "SALE_CASH" -> {
                            if (targetRef != null && targetSnap?.exists() == true) {
                                transaction.delete(targetRef)
                            }
                            if (itemRef != null && itemSnap?.exists() == true && qtyDelta > 0L) {
                                transaction.update(
                                    itemRef,
                                    mapOf(
                                        "quantity" to FieldValue.increment(qtyDelta),
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                        }

                        "SALE_CREDIT" -> {
                            if (targetRef != null && targetSnap?.exists() == true) {
                                transaction.delete(targetRef)
                            }
                            if (secondaryRef != null && secondarySnap?.exists() == true) {
                                transaction.delete(secondaryRef)
                            }
                            if (itemRef != null && itemSnap?.exists() == true && qtyDelta > 0L) {
                                transaction.update(
                                    itemRef,
                                    mapOf(
                                        "quantity" to FieldValue.increment(qtyDelta),
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                        }

                        "CREDIT_NEW" -> {
                            if (targetRef != null && targetSnap?.exists() == true) {
                                transaction.delete(targetRef)
                            }
                        }

                        "CREDIT_PAYMENT" -> {
                            if (targetRef != null && targetSnap?.exists() == true && amtDelta > 0.0) {
                                val oldPaid = targetSnap.getDouble("paidAmount") ?: 0.0
                                val totalAmt = targetSnap.getDouble("totalAmount") ?: 0.0
                                val revertedPaid = (oldPaid - amtDelta).coerceAtLeast(0.0).coerceAtMost(totalAmt)
                                val revertedStatus = when {
                                    revertedPaid >= totalAmt && totalAmt > 0.0 -> CreditStatus.PAID.name
                                    revertedPaid > 0.0 -> CreditStatus.PARTIAL.name
                                    else -> CreditStatus.NOT_PAID.name
                                }
                                transaction.update(
                                    targetRef,
                                    mapOf(
                                        "paidAmount" to revertedPaid,
                                        "status" to revertedStatus,
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                        }

                        "CREDIT_ADD_MORE" -> {
                            if (targetRef != null && targetSnap?.exists() == true) {
                                val oldQty = targetSnap.getLong("quantity") ?: 1L
                                val oldTotal = targetSnap.getDouble("totalAmount") ?: 0.0
                                val oldPaid = targetSnap.getDouble("paidAmount") ?: 0.0
                                val revertedQty = (oldQty - qtyDelta).coerceAtLeast(1L)
                                val revertedTotal = (oldTotal - amtDelta).coerceAtLeast(oldPaid).coerceAtLeast(0.0)
                                val revertedStatus = when {
                                    oldPaid >= revertedTotal && revertedTotal > 0.0 -> CreditStatus.PAID.name
                                    oldPaid > 0.0 -> CreditStatus.PARTIAL.name
                                    else -> CreditStatus.NOT_PAID.name
                                }
                                transaction.update(
                                    targetRef,
                                    mapOf(
                                        "quantity" to revertedQty,
                                        "totalAmount" to revertedTotal,
                                        "status" to revertedStatus,
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                        }

                        "STOCK_ADD" -> {
                            if (targetCollection == "locations") {
                                if (targetRef != null && targetSnap?.exists() == true && targetId != "loc_main_shop") {
                                    transaction.delete(targetRef)
                                }
                            } else {
                                if (itemRef != null && itemSnap?.exists() == true) {
                                    transaction.delete(itemRef)
                                } else if (targetRef != null && targetSnap?.exists() == true) {
                                    transaction.delete(targetRef)
                                }
                            }
                        }

                        "STOCK_EDIT" -> {
                            if (itemRef != null && itemSnap?.exists() == true) {
                                val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                                val prevQty = actSnap.getLong("previousQuantity") ?: activity.previousQuantity
                                val prevCost = actSnap.getDouble("previousCostPrice") ?: activity.previousCostPrice
                                val prevSell = actSnap.getDouble("previousSellingPrice") ?: activity.previousSellingPrice
                                val prevName = actSnap.getString("previousName") ?: activity.previousName
                                if (prevQty != null && prevQty >= 0L) updates["quantity"] = prevQty
                                if (prevCost != null && prevCost >= 0.0) updates["costPrice"] = prevCost
                                if (prevSell != null && prevSell >= 0.0) updates["defaultSellingPrice"] = prevSell
                                if (!prevName.isNullOrBlank()) updates["name"] = prevName
                                if (updates.size > 1) {
                                    transaction.update(itemRef, updates)
                                }
                            }
                        }

                        "STOCK_TRANSFER" -> {
                            if (itemRef != null && itemSnap?.exists() == true && qtyDelta > 0L) {
                                transaction.update(
                                    itemRef,
                                    mapOf(
                                        "quantity" to FieldValue.increment(qtyDelta),
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                            if (secondaryRef != null && secondarySnap?.exists() == true) {
                                val secExisted = actSnap.getBoolean("secondaryExisted") ?: activity.secondaryExisted ?: true
                                val curSecQty = secondarySnap.getLong("quantity") ?: 0L
                                if (!secExisted && curSecQty <= qtyDelta) {
                                    transaction.delete(secondaryRef)
                                } else if (qtyDelta > 0L) {
                                    val newSecQty = (curSecQty - qtyDelta).coerceAtLeast(0L)
                                    transaction.update(
                                        secondaryRef,
                                        mapOf(
                                            "quantity" to newSecQty,
                                            "updatedAt" to FieldValue.serverTimestamp()
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Always update approval status while preserving notification record
                transaction.update(
                    actRef,
                    mapOf(
                        "approvalStatus" to newStatus,
                        "reviewedBy" to reviewerName,
                        "reviewedAtMillis" to reviewedMillis,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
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
            check(uid in shop.effectiveAdminUids && actor.isAdminSession) { "Only Admin can assign tasks" }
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
            check(uid in shop.effectiveAdminUids && actor.isAdminSession) { "Only Admin can delete tasks" }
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
        amount: Double,
        targetCollection: String? = null,
        targetId: String? = null,
        secondaryId: String? = null,
        itemId: String? = null,
        quantityDelta: Long? = null,
        amountDelta: Double? = null,
        previousQuantity: Long? = null,
        previousCostPrice: Double? = null,
        previousSellingPrice: Double? = null,
        previousName: String? = null,
        secondaryExisted: Boolean? = null
    ) {
        val actRef = shopRef(shop.id).collection("activities").document()
        val isWorkerReviewable = actor is StaffSession.Worker && !actor.worker.hasAdminAccess
        val status = if (isWorkerReviewable) ApprovalStatus.PENDING.name else ApprovalStatus.ACCEPTED.name
        val payload = mapOf(
            "shopId" to shop.id,
            "ownerId" to shop.ownerId,
            "memberUids" to shop.memberUids,
            "adminUids" to shop.effectiveAdminUids,
            "actorId" to actor.actorId,
            "actorName" to actor.actorName,
            "actionType" to actionType,
            "summary" to summary.take(300),
            "locationName" to locationName?.take(80),
            "amount" to amount,
            "eventEpochMillis" to System.currentTimeMillis(),
            "approvalStatus" to status,
            "targetCollection" to targetCollection,
            "targetId" to targetId,
            "secondaryId" to secondaryId,
            "itemId" to itemId,
            "quantityDelta" to quantityDelta,
            "amountDelta" to amountDelta,
            "previousQuantity" to previousQuantity,
            "previousCostPrice" to previousCostPrice,
            "previousSellingPrice" to previousSellingPrice,
            "previousName" to previousName?.take(120),
            "secondaryExisted" to secondaryExisted,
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
            check(shop.ownerId == uid && actor is StaffSession.Admin) { "Only primary Shop Owner can reset shop data" }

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
                            "adminUids" to listOf(uid),
                            "adminEmails" to emptyList<String>(),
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
        val needsMemberSync = shop.memberUids.size > 1
        val needsAdminSync = shop.effectiveAdminUids.size > 1
        if (shop.ownerId != uid || (!needsMemberSync && !needsAdminSync)) return
        val subcollections = if (needsMemberSync) {
            listOf(
                "locations", "items", "sales", "credits",
                "workers", "tasks", "attendance", "activities"
            )
        } else {
            listOf("activities")
        }
        try {
            var batch = db.batch()
            var pendingUpdates = 0
            for (col in subcollections) {
                val snap = if (col == "activities") {
                    shopRef(shop.id).collection(col).whereEqualTo("ownerId", uid).get().await()
                } else {
                    shopRef(shop.id).collection(col).whereArrayContains("memberUids", uid).get().await()
                }
                for (doc in snap.documents) {
                    val docMembers = (doc.get("memberUids") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                    val docAdmins = (doc.get("adminUids") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                    val membersNeedUpdate = needsMemberSync && !docMembers.containsAll(shop.memberUids)
                    val adminsNeedUpdate = (col == "activities") && !docAdmins.containsAll(shop.effectiveAdminUids)
                    if (membersNeedUpdate || adminsNeedUpdate) {
                        val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                        if (membersNeedUpdate) updates["memberUids"] = shop.memberUids
                        if (adminsNeedUpdate) updates["adminUids"] = shop.effectiveAdminUids
                        batch.update(doc.reference, updates)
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
