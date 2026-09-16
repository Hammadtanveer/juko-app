package com.juko.app.core.network.dto

import com.juko.app.core.model.CustomerBookingModel
import com.juko.app.core.model.PublishedRideModel
import com.juko.app.core.model.RouteLocation
import com.juko.app.core.network.createJson
import com.juko.app.feature.inbox.presentation.ConversationItem
import com.juko.app.feature.profile.presentation.VehicleItem
import com.juko.app.feature.sidebar.presentation.UserReviewItem
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DtoSerializationTest {

    private val json = createJson()

    @Test
    fun rideDtoSerializationAndMapping() {
        val jsonString = """
            {
                "id": "ride_101",
                "origin": "Delhi",
                "destination": "Chandigarh",
                "intermediate_stops": ["Sonipat", "Panipat", "Ambala"],
                "departure_date": "Tomorrow",
                "departure_time": "06:30 AM",
                "status": "Active",
                "filled_seats": 2,
                "total_seats": 4,
                "price_per_seat": 550,
                "vehicle_name": "Honda City",
                "driver_name": "Karan Sharma",
                "driver_rating": 4.9,
                "is_driver_verified": true,
                "duration_minutes": 240,
                "route_locations": [
                    {
                        "id": "loc_1",
                        "name": "Delhi Kashmere Gate",
                        "order": 0,
                        "is_source": true,
                        "is_destination": false,
                        "estimated_time": "06:30 AM",
                        "price_from_previous": 0
                    },
                    {
                        "id": "loc_2",
                        "name": "Chandigarh ISBT",
                        "order": 1,
                        "is_source": false,
                        "is_destination": true,
                        "estimated_time": "10:30 AM",
                        "price_from_previous": 550
                    }
                ],
                "extra_backend_field": "should_be_ignored"
            }
        """.trimIndent()

        val dto = json.decodeFromString<RideDto>(jsonString)
        assertEquals("ride_101", dto.id)
        assertEquals("Delhi", dto.origin)
        assertEquals(3, dto.intermediateStops.size)
        assertEquals(2, dto.routeLocations.size)

        // Test mapping to PublishedRideModel
        val domainModel = dto.toPublishedRideModel()
        assertEquals("ride_101", domainModel.id)
        assertEquals("Karan Sharma", domainModel.driverName)
        assertEquals(2, domainModel.routeLocations.size)
        assertTrue(domainModel.routeLocations.first().isSource)

        // Test reverse mapping toDto
        val backToDto = domainModel.toDto()
        assertEquals(dto.id, backToDto.id)
        assertEquals(dto.pricePerSeat, backToDto.pricePerSeat)

        // Test mapping to SearchRideItem
        val searchItem = dto.toSearchRideItem()
        assertEquals("ride_101", searchItem.id)
        assertEquals(2, searchItem.seatsLeft)
        assertEquals(550, searchItem.price)
    }

    @Test
    fun bookingDtosSerializationAndMapping() {
        val bookingJson = """
            {
                "id": "bk_500",
                "ride_id": "ride_101",
                "origin": "Delhi",
                "boarding_stop": "Sonipat",
                "destination": "Chandigarh",
                "departure_date": "2026-09-15",
                "departure_time": "07:15 AM",
                "driver_name": "Karan Sharma",
                "vehicle_name": "Honda City",
                "seats_booked": 2,
                "total_fare": 900,
                "boarding_pin": "4491",
                "status": "Confirmed"
            }
        """.trimIndent()

        val bookingDto = json.decodeFromString<CustomerBookingDto>(bookingJson)
        assertEquals("bk_500", bookingDto.id)
        assertEquals("4491", bookingDto.boardingPin)

        val bookingModel = bookingDto.toDomain()
        assertEquals("bk_500", bookingModel.id)
        assertEquals(900, bookingModel.totalFare)

        val encoded = json.encodeToString(bookingModel.toDto())
        assertTrue(encoded.contains("\"id\":\"bk_500\""))
    }

    @Test
    fun vehicleAndReviewDtoSerializationAndMapping() {
        val vehicle = VehicleItem(
            id = "veh_99",
            brand = "Hyundai",
            model = "Creta",
            plateNumber = "HR 26 AB 1234",
            seatingCapacity = 5,
            photos = listOf("https://example.com/creta.jpg")
        )

        val vehicleDto = vehicle.toDto()
        assertEquals("Creta", vehicleDto.model)
        val vehicleDomain = vehicleDto.toDomain()
        assertEquals("HR 26 AB 1234", vehicleDomain.plateNumber)

        val review = UserReviewItem(
            id = "rev_1",
            reviewerName = "Pooja",
            reviewerAvatar = null,
            role = "Passenger",
            route = "Delhi -> Dehradun",
            rating = 5,
            date = "2 days ago",
            comment = "Great driving, on time!"
        )

        val reviewDto = review.toDto()
        val reviewJson = json.encodeToString(reviewDto)
        val parsedReviewDto = json.decodeFromString<ReviewDto>(reviewJson)
        assertEquals("Pooja", parsedReviewDto.toDomain().reviewerName)
        assertEquals(5, parsedReviewDto.rating)
    }

    @Test
    fun conversationAndChatDtoSerializationAndMapping() {
        val conv = ConversationItem(
            id = "conv_1",
            participantName = "Rahul",
            avatarUrl = null,
            route = "Delhi -> Jaipur",
            lastMessage = "Reached boarding point",
            timeAgo = "5m ago",
            isUnread = true,
            isOnline = true
        )

        val convDto = conv.toDto()
        val convJson = json.encodeToString(convDto)
        val parsedConvDto = json.decodeFromString<ConversationDto>(convJson)
        assertEquals("Rahul", parsedConvDto.toDomain().participantName)
        assertTrue(parsedConvDto.isOnline)

        val chatMessage = ChatMessageDto(
            id = "msg_1",
            conversationId = "conv_1",
            senderId = "usr_100",
            text = "I am waiting outside",
            timestamp = 1757800000L,
            isMine = true
        )
        val chatJson = json.encodeToString(chatMessage)
        val parsedMsg = json.decodeFromString<ChatMessageDto>(chatJson)
        assertEquals("I am waiting outside", parsedMsg.text)
        assertTrue(parsedMsg.isMine)
    }
}
