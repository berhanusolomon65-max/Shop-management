package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class LocationType { SHOP, STORE }
enum class PaymentMethod { CASH, CREDIT }
enum class CreditDirection { GIVEN, RECEIVED }
enum class CreditStatus { NOT_PAID, PARTIAL, PAID }
enum class AccountStatus { ACTIVE, INACTIVE }
enum class TaskPriority { LOW, MEDIUM, HIGH }
enum class TaskStatus { PENDING, IN_PROGRESS, COMPLETED }
enum class AttendanceStatus { CLOCKED_IN, CLOCKED_OUT }
enum class ApprovalStatus { PENDING, ACCEPTED, DISACCEPTED }

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val phone: String? = null,
    val activeShopId: String = "",
    val activeWorkerId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class BootstrapState(
    val shopId: String,
    val activeWorkerId: String? = null
)

data class JoinShopResult(
    val shopId: String,
    val worker: WorkerAccount? = null
)

@Keep
@IgnoreExtraProperties
data class Shop(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val adminEmails: List<String> = emptyList(),
    val name: String = "My Shop",
    val adminPinHash: String = "",
    val lastInviteCode: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val effectiveAdminUids: List<String>
        get() = (listOf(ownerId) + adminUids).filter { it.isNotBlank() }.distinct()
}

@Keep
@IgnoreExtraProperties
data class ShopInvite(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val shopName: String = "",
    val ownerId: String = "",
    val workerId: String = "",
    val workerUsername: String = "",
    val workerEmail: String? = null,
    val passcodeHash: String = "",
    val hasAdminAccess: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StockLocation(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val locationType: String = LocationType.STORE.name,
    val description: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedType: LocationType
        get() = enumValues<LocationType>().firstOrNull { it.name == locationType } ?: LocationType.STORE
}

@Keep
@IgnoreExtraProperties
data class InventoryItem(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val locationId: String = "",
    val locationName: String = "",
    val name: String = "",
    val brand: String? = null,
    val category: String? = null,
    val quantity: Long = 0L,
    val costPrice: Double = 0.0,
    val defaultSellingPrice: Double = 0.0,
    val lowStockThreshold: Long = 3L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SaleRecord(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val locationId: String = "",
    val locationName: String = "",
    val locationType: String = LocationType.SHOP.name,
    val itemId: String = "",
    val itemName: String = "",
    val quantity: Long = 1L,
    val unitCostPrice: Double = 0.0,
    val unitSellingPrice: Double = 0.0,
    val totalAmount: Double = 0.0,
    val profitAmount: Double = 0.0,
    val paymentMethod: String = PaymentMethod.CASH.name,
    val customerName: String? = null,
    val creditId: String? = null,
    val workerId: String = "",
    val workerName: String = "",
    val saleEpochMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedPaymentMethod: PaymentMethod
        get() = enumValues<PaymentMethod>().firstOrNull { it.name == paymentMethod } ?: PaymentMethod.CASH
}

@Keep
@IgnoreExtraProperties
data class CreditRecord(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val creditDirection: String = CreditDirection.GIVEN.name,
    val personName: String = "",
    val itemName: String = "",
    val quantity: Long = 1L,
    val totalAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val status: String = CreditStatus.NOT_PAID.name,
    val notes: String? = null,
    val saleId: String? = null,
    val workerId: String = "",
    val workerName: String = "",
    val creditEpochMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedDirection: CreditDirection
        get() = enumValues<CreditDirection>().firstOrNull { it.name == creditDirection } ?: CreditDirection.GIVEN

    val parsedStatus: CreditStatus
        get() = enumValues<CreditStatus>().firstOrNull { it.name == status } ?: CreditStatus.NOT_PAID

    val remainingAmount: Double
        get() = (totalAmount - paidAmount).coerceAtLeast(0.0)
}

@Keep
@IgnoreExtraProperties
data class WorkerAccount(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val fullName: String = "",
    val username: String = "",
    val email: String? = null,
    val passcodeHash: String = "",
    val roleTitle: String = "Sales Staff",
    val phone: String? = null,
    val accountStatus: String = AccountStatus.ACTIVE.name,
    val linkedUid: String? = null,
    val canSell: Boolean = true,
    val canAddStock: Boolean = false,
    val canEditStock: Boolean = false,
    val canAddCredit: Boolean = false,
    val canIncreaseCredit: Boolean = false,
    val canRecordPayment: Boolean = false,
    val canDelete: Boolean = false,
    val canViewReports: Boolean = false,
    val canEditProfile: Boolean = false,
    val hasAdminAccess: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: AccountStatus
        get() = enumValues<AccountStatus>().firstOrNull { it.name == accountStatus } ?: AccountStatus.ACTIVE
}

@Keep
@IgnoreExtraProperties
data class WorkerTask(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val description: String? = null,
    val assignedWorkerId: String = "",
    val assignedWorkerName: String = "",
    val priority: String = TaskPriority.MEDIUM.name,
    val status: String = TaskStatus.PENDING.name,
    val dueEpochMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedPriority: TaskPriority
        get() = enumValues<TaskPriority>().firstOrNull { it.name == priority } ?: TaskPriority.MEDIUM

    val parsedStatus: TaskStatus
        get() = enumValues<TaskStatus>().firstOrNull { it.name == status } ?: TaskStatus.PENDING
}

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val workerId: String = "",
    val workerName: String = "",
    val dateKey: String = "",
    val checkInMillis: Long = 0L,
    val checkOutMillis: Long = 0L,
    val status: String = AttendanceStatus.CLOCKED_IN.name,
    val note: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: AttendanceStatus
        get() = enumValues<AttendanceStatus>().firstOrNull { it.name == status } ?: AttendanceStatus.CLOCKED_IN
}

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val actorId: String = "",
    val actorName: String = "",
    val actionType: String = "",
    val summary: String = "",
    val locationName: String? = null,
    val amount: Double = 0.0,
    val eventEpochMillis: Long = 0L,
    val approvalStatus: String = ApprovalStatus.ACCEPTED.name,
    val reviewedBy: String? = null,
    val reviewedAtMillis: Long? = null,
    val targetCollection: String? = null,
    val targetId: String? = null,
    val secondaryId: String? = null,
    val itemId: String? = null,
    val quantityDelta: Long? = null,
    val amountDelta: Double? = null,
    val previousQuantity: Long? = null,
    val previousCostPrice: Double? = null,
    val previousSellingPrice: Double? = null,
    val previousName: String? = null,
    val secondaryExisted: Boolean? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedApprovalStatus: ApprovalStatus
        get() = enumValues<ApprovalStatus>().firstOrNull { it.name == approvalStatus } ?: ApprovalStatus.ACCEPTED

    val isReversibleAction: Boolean
        get() = actionType in setOf(
            "SALE_CASH", "SALE_CREDIT",
            "CREDIT_NEW", "CREDIT_PAYMENT", "CREDIT_ADD_MORE",
            "STOCK_ADD", "STOCK_EDIT", "STOCK_TRANSFER"
        )
}

sealed class StaffSession {
    data class Admin(val uid: String, val displayName: String) : StaffSession()
    data class Worker(val worker: WorkerAccount) : StaffSession()

    val actorId: String
        get() = when (this) {
            is Admin -> uid
            is Worker -> worker.id
        }

    val actorName: String
        get() = when (this) {
            is Admin -> displayName.ifBlank { "Admin" }
            is Worker -> worker.fullName
        }

    val isAdminSession: Boolean
        get() = this is Admin || (this is Worker && worker.parsedStatus == AccountStatus.ACTIVE && worker.hasAdminAccess)

    val isAccessEnabled: Boolean
        get() = when (this) {
            is Admin -> true
            is Worker -> worker.parsedStatus == AccountStatus.ACTIVE
        }

    val canSell: Boolean
        get() = isAdminSession || (this is Worker && worker.parsedStatus == AccountStatus.ACTIVE && worker.canSell)

    val canAddStock: Boolean
        get() = isAdminSession || (this is Worker && worker.parsedStatus == AccountStatus.ACTIVE && worker.canAddStock)

    val canEditStock: Boolean
        get() = isAdminSession || (this is Worker && worker.parsedStatus == AccountStatus.ACTIVE && worker.canEditStock)

    val canAddCredit: Boolean
        get() = isAdminSession || (this is Worker && worker.parsedStatus == AccountStatus.ACTIVE && worker.canAddCredit)

    val canIncreaseCredit: Boolean
        get() = isAdminSession || (this is Worker && worker.parsedStatus == AccountStatus.ACTIVE && worker.canIncreaseCredit)

    val canRecordPayment: Boolean
        get() = isAdminSession || (this is Worker && worker.parsedStatus == AccountStatus.ACTIVE && worker.canRecordPayment)

    val canDelete: Boolean
        get() = isAdminSession || (this is Worker && worker.parsedStatus == AccountStatus.ACTIVE && worker.canDelete)

    val canViewReports: Boolean
        get() = isAdminSession || (this is Worker && worker.parsedStatus == AccountStatus.ACTIVE && worker.canViewReports)

    val canEditProfile: Boolean
        get() = isAdminSession || (this is Worker && worker.parsedStatus == AccountStatus.ACTIVE && worker.canEditProfile)
}
