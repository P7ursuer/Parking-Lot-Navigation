package com.example.parkinglotnavigation.data

/** 车位实时状态 */
enum class SpotStatus { FREE, OCCUPIED, RESERVED_OTHER, RESERVED_MINE }

/** 平面图坐标（单位：米） */
data class MapPoint(val x: Float, val y: Float)

/** 行驶车道，oneWay 表示场内单行道 */
data class Lane(val start: MapPoint, val end: MapPoint, val oneWay: Boolean = true)

/** 承重柱 */
data class Pillar(val x: Float, val y: Float, val width: Float = 1.6f, val height: Float = 1.6f)

enum class LandmarkType { ENTRANCE, EXIT, ELEVATOR, STAIRS }

/** 场内关键设施（入口、出口、电梯厅、楼梯） */
data class Landmark(val type: LandmarkType, val x: Float, val y: Float, val label: String)

/** 路网节点（车道中心线交点） */
data class MapNode(val id: String, val x: Float, val y: Float)

/** 有向路网边：单行道只存在一个方向 */
data class MapEdge(val from: String, val to: String)

/** 室内定位蓝牙信标（iBeacon） */
data class Beacon(
    val id: String,
    val floorId: String,
    val uuid: String,
    val major: Int,
    val minor: Int,
    val x: Float,
    val y: Float
)

/** 车位 */
data class Spot(
    val id: String,
    val code: String,
    val floorId: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val accessNodeId: String,
    val charging: Boolean,
    val nearElevator: Boolean,
    val positionDesc: String
) {
    val centerX: Float get() = x + width / 2f
    val centerY: Float get() = y + height / 2f
}

/** 一个楼层的室内地图（几何全部来自后台配置包，客户端不再内置） */
data class IndoorFloor(
    val id: String,
    val name: String,
    val width: Float,
    val height: Float,
    val spots: List<Spot>,
    val lanes: List<Lane>,
    val pillars: List<Pillar>,
    val landmarks: List<Landmark>,
    val nodes: List<MapNode>,
    val edges: List<MapEdge>,
    val beacons: List<Beacon>,
    val entryNodeId: String,
    val exitNodeId: String,
    val elevatorX: Float,
    val sortOrder: Int = 0,
    val planImageUrl: String? = null,
    val planWidthPx: Int? = null,
    val planHeightPx: Int? = null,
    val metersPerPx: Float? = null
)

/** 已接入室内导航的停车场 */
data class ParkingLot(
    val id: String,
    val name: String,
    val address: String,
    val distanceMeters: Int,
    val openHours: String,
    val priceDescription: String,
    val tags: List<String>,
    val latitude: Double,
    val longitude: Double,
    val entranceName: String,
    val geoFenceMeters: Int,
    val floors: List<IndoorFloor>,
    val entryFloorId: String,
    val navEnabled: Boolean = true
) {
    val totalSpots: Int get() = floors.sumOf { it.spots.size }
    val entryFloor: IndoorFloor? get() = floors.firstOrNull { it.id == entryFloorId } ?: floors.firstOrNull()
}

enum class ReservationStatus { ACTIVE, CANCELLED, EXPIRED, ARRIVED }

/** 车位预约记录 */
data class Reservation(
    val id: String,
    val lotId: String,
    val lotName: String,
    val floorId: String,
    val floorName: String,
    val spotId: String,
    val spotCode: String,
    val createdAt: Long,
    val expiresAt: Long,
    val status: ReservationStatus
)

enum class LoginMethod { PHONE, WECHAT, ACCOUNT }

/** 停车订单（缴费页） */
data class ParkingOrder(
    val orderNo: String,
    val lotName: String,
    val plateNo: String,
    val entranceTime: Long,
    val exitTime: Long?,
    val parkingMinutes: Int,
    val feeAmount: Double,
    val discountAmount: Double,
    val payAmount: Double,
    val payStatus: String,
    val payChannel: String?,
    val payTime: Long?,
    val settled: Boolean
) {
    val paid: Boolean get() = payStatus == "PAID"

    /** 已出场结算且未支付，才允许在线缴费 */
    val payable: Boolean get() = payStatus == "UNPAID" && settled

    /** 车辆仍在场内，可查看当前费用并预缴 */
    val running: Boolean get() = !settled && payStatus != "PAID"
}

/** 车主绑定车牌 */
data class Vehicle(
    val id: Long,
    val plateNo: String,
    val isDefault: Boolean
)

/** 我的月卡 */
data class MonthlyCard(
    val id: Long,
    val plateNo: String,
    val cardType: String,
    val startTime: Long?,
    val endTime: Long?,
    val price: Double,
    val status: String,
    val autoRenew: Boolean,
    val daysLeft: Int?
) {
    val active: Boolean get() = status == "ACTIVE"
    val yearCard: Boolean get() = cardType == "YEAR"
}

/** 开卡价格 */
data class MonthlyCardPrices(
    val monthPrice: Double,
    val yearPrice: Double
)

data class MonthlyCardOverview(
    val cards: List<MonthlyCard>,
    val prices: MonthlyCardPrices
)

/** 站内消息 */
data class AppNotice(
    val id: Long,
    val type: String,
    val title: String,
    val content: String,
    val relatedNo: String?,
    val read: Boolean,
    val createTime: Long
)

data class NoticeOverview(
    val unread: Int,
    val notices: List<AppNotice>
)

/** 发票申请 */
data class InvoiceRecord(
    val id: Long,
    val orderNo: String,
    val plateNo: String?,
    val amount: Double,
    val titleType: String,
    val titleName: String,
    val taxNo: String?,
    val email: String?,
    val status: String,
    val remark: String?,
    val createTime: Long
)

/** 退款申请 */
data class RefundRecord(
    val orderNo: String,
    val refundNo: String,
    val amount: Double,
    val reason: String?,
    val status: String,
    val remark: String?,
    val createTime: Long
)

/** 车辆当前在场信息（反向寻车） */
data class CurrentParking(
    val parked: Boolean,
    val orderNo: String?,
    val plateNo: String,
    val lotId: String?,
    val lotName: String?,
    val floorId: String?,
    val floorName: String?,
    val spotId: String?,
    val spotNo: String?,
    val entranceTime: Long?,
    val parkingMinutes: Int,
    val feeAmount: Double,
    val paidAmount: Double,
    val payStatus: String
)

/** 出场前费用试算 */
data class FeeQuote(
    val orderNo: String,
    val plateNo: String,
    val lotName: String?,
    val entranceTime: Long,
    val parkingMinutes: Int,
    val feeAmount: Double,
    val monthlyCard: Boolean,
    val prepaid: Boolean,
    val paidAmount: Double
)

data class UserSession(
    val phone: String,
    val nickname: String,
    val method: LoginMethod,
    val loginAt: Long,
    /** 账号密码注册的登录账号（手机号用户为空） */
    val account: String = ""
)

/** 注册页图形验证码：key 用于提交校验，image 为 data:image/png;base64 前缀的图片 */
data class CaptchaChallenge(
    val key: String,
    val image: String
)

enum class DistanceUnit { METER, KILOMETER }

data class AppSettings(
    val voiceGuidance: Boolean = true,
    val distanceUnit: DistanceUnit = DistanceUnit.METER,
    val notifications: Boolean = true
)

/** 仓库统一暴露的 UI 状态 */
data class ParkingState(
    val lots: List<ParkingLot>,
    val spotStatuses: Map<String, SpotStatus>,
    val reservations: List<Reservation>,
    val favorites: Set<String>,
    val settings: AppSettings,
    val user: UserSession?,
    /** 后台配置包版本，来自 /api/app/bootstrap */
    val configRev: Long? = null,
    /** 预约保留时长（分钟），由配置包下发 */
    val reservationHoldMinutes: Int = 30,
    /** 未读站内消息数，来自 /api/app/me */
    val unreadNotices: Int = 0
) {
    fun statusOf(spotId: String): SpotStatus = spotStatuses[spotId] ?: SpotStatus.FREE

    fun freeCount(lot: ParkingLot): Int =
        lot.floors.sumOf { floor -> floor.spots.count { statusOf(it.id) == SpotStatus.FREE } }

    fun activeReservation(lotId: String, now: Long = System.currentTimeMillis()): Reservation? =
        reservations.firstOrNull {
            it.lotId == lotId && it.status == ReservationStatus.ACTIVE && it.expiresAt > now
        }

    fun spotById(spotId: String): Pair<ParkingLot, Spot>? {
        lots.forEach { lot ->
            lot.floors.forEach { floor ->
                floor.spots.firstOrNull { it.id == spotId }?.let { return lot to it }
            }
        }
        return null
    }
}
