package com.juko.app.core.network.dto

import com.juko.app.core.model.PublishedRideModel
import com.juko.app.core.network.createJson
import com.juko.app.feature.inbox.presentation.ConversationItem
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DtoSerializationTest {

    private val json = createJson()

    @Test
    fun retrieveVehicleDetailResponseDtoSerialization() {
        val jsonPayload = """
            {
              "data": {
                "id": 10,
                "images": [
                  {
                    "id": 1,
                    "uuid": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                    "image": "/media/vehicles/car.jpg",
                    "vehicle": 10
                  }
                ],
                "uuid": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                "plate_number": "DL 01 AB 1234",
                "seats_capacity": 4,
                "name": "Maruti Suzuki Swift",
                "has_roof_rack": true,
                "driver": 5
              },
              "errors": null
            }
        """.trimIndent()

        val response = json.decodeFromString<RetrieveVehicleDetailResponseDto>(jsonPayload)
        assertNotNull(response.data)
        val vehicle = response.data
        assertEquals(10, vehicle.id)
        assertEquals("DL 01 AB 1234", vehicle.plateNumber)
        assertEquals(4, vehicle.seatsCapacity)
        assertEquals(1, vehicle.images.size)
        assertEquals("/media/vehicles/car.jpg", vehicle.images.first().image)
        assertTrue(vehicle.hasRoofRack)

        val domain = vehicle.toDomain("https://dev.juko.co.in")
        assertEquals("DL 01 AB 1234", domain.plateNumber)
        assertEquals("10", domain.id)
        assertEquals("https://dev.juko.co.in/media/vehicles/car.jpg", domain.photos.first())
        assertEquals("https://dev.juko.co.in/media/vehicles/car.jpg", domain.imageUrl)
    }

    @Test
    fun updateVehicleDetailResponseDtoSerialization() {
        val jsonPayload = """
            {
              "data": {
                "id": 12,
                "uuid": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                "plate_number": "UP 14 XY 9876",
                "seats_capacity": 7,
                "name": "Toyota Innova",
                "has_roof_rack": true,
                "driver": 3
              },
              "errors": null
            }
        """.trimIndent()

        val response = json.decodeFromString<UpdateVehicleDetailResponseDto>(jsonPayload)
        assertNotNull(response.data)
        val vehicle = response.data
        assertEquals(12, vehicle.id)
        assertEquals("UP 14 XY 9876", vehicle.plateNumber)
        assertEquals(7, vehicle.seatsCapacity)
        assertEquals("Toyota Innova", vehicle.name)
        assertTrue(vehicle.hasRoofRack)
        assertEquals(3, vehicle.driver)

        val domain = vehicle.toDomain()
        assertEquals("UP 14 XY 9876", domain.plateNumber)
        assertEquals("Toyota", domain.brand)
        assertEquals("Innova", domain.model)
        assertEquals(7, domain.seatingCapacity)
    }

    @Test
    fun searchRidesApiRequestDtoSerializationMatchesSwaggerSpec() {
        val request = SearchRidesApiRequestDto(
            pickupLatitude = "-.98006",
            pickupLongitude = "-443",
            destinationLatitude = "10.796994",
            destinationLongitude = "-40",
            seats = 1,
            date = "2026-09-16",
            time = "06:54:30.104Z",
            sort = "earliest_departure"
        )
        val jsonString = json.encodeToString(request)
        assertTrue(jsonString.contains("\"pickup_latitude\":\"-.98006\""))
        assertTrue(jsonString.contains("\"pickup_longitude\":\"-443\""))
        assertTrue(jsonString.contains("\"destination_latitude\":\"10.796994\""))
        assertTrue(jsonString.contains("\"destination_longitude\":\"-40\""))
        assertTrue(jsonString.contains("\"seats\":1"))
        assertTrue(jsonString.contains("\"date\":\"2026-09-16\""))
        assertTrue(jsonString.contains("\"time\":\"06:54:30.104Z\""))
        assertTrue(jsonString.contains("\"sort\":\"earliest_departure\""))
    }

    @Test
    fun searchRidesApiResponseDtoDeserializationMatchesSwaggerSpec() {
        val swaggerJson = """
            {
              "data": [
                {
                  "id": 42,
                  "driver": {
                    "id": 7,
                    "name": "Alex Rivera",
                    "email": "alex@example.com",
                    "phone_number": "+919876543210",
                    "profile_image": "https://example.com/avatar.jpg"
                  },
                  "vehicle": 12,
                  "source": "Delhi",
                  "destination": "Seohara",
                  "start_time": "2026-09-16T06:54:30.149Z",
                  "end_time": "2026-09-16T08:54:30.149Z",
                  "price_per_seat": "23",
                  "available_seats": 3,
                  "allow_full_vehicle": true,
                  "whole_car_price": "5939513",
                  "source_point": "Delhi Point",
                  "destination_point": "Seohara Point",
                  "average_rating": "4.9",
                  "stops": [
                    {
                      "id": 1,
                      "source_point": "Gajraula",
                      "uuid": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                      "location": "Gajraula Highway"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val response = json.decodeFromString<SearchRidesApiResponseDto>(swaggerJson)
        assertEquals(1, response.data.size)
        val item = response.data[0]
        assertEquals("42", item.id)
        assertEquals("Alex Rivera", item.driver?.name)
        assertEquals("23", item.pricePerSeat)
        assertEquals(3, item.availableSeats)
        assertEquals(1, item.stops.size)
        assertEquals("Gajraula Highway", item.stops[0].location)

        val domainItem = item.toSearchRideItem()
        assertEquals("42", domainItem.id)
        assertEquals(23, domainItem.price)
        assertEquals("Delhi", domainItem.departureLocation)
        assertEquals("Seohara", domainItem.arrivalLocation)
        assertEquals(4.9, domainItem.driverRating)
        assertEquals(3, domainItem.seatsLeft)
        assertEquals("Gajraula Highway", domainItem.viaStops)
    }

    @Test
    fun lenientStringSerializerHandlesNumericAndStringTypes() {
        val numericJson = """
            {
              "data": [
                {
                  "id": 1,
                  "source": "A",
                  "destination": "B",
                  "price_per_seat": 150,
                  "whole_car_price": 500,
                  "average_rating": 4.5
                }
              ]
            }
        """.trimIndent()

        val parsed = json.decodeFromString<SearchRidesApiResponseDto>(numericJson)
        assertEquals("150", parsed.data[0].pricePerSeat)
        assertEquals("500", parsed.data[0].wholeCarPrice)
        assertEquals("4.5", parsed.data[0].averageRating)
        assertEquals(150, parsed.data[0].toSearchRideItem().price)
    }

    @Test
    fun createBookingInputAndResponseSerialization() {
        val input = CreateBookingInputDto(
            ride = 10,
            bookingType = 1,
            seats = listOf(BookingSeatItemDto(seatType = 2, count = 2)),
            source = "Islamabad",
            destination = "Lahore",
            pickupLatitude = "33.6844",
            pickupLongitude = "73.0479",
            destinationLatitude = "31.5204",
            destinationLongitude = "74.3587"
        )
        val encoded = json.encodeToString(input)
        assertTrue(encoded.contains("\"ride\":10"))
        assertTrue(encoded.contains("\"seats\":[{\"seat_type\":2,\"count\":2}]"))

        val responseJson = """
            {
              "data": {
                "id": 12,
                "uuid": "8b51d454-94ec-4f81-9b16-9289299487c6",
                "seats_booked": 2,
                "booking_type": 1,
                "seat_type": 2,
                "source": "Islamabad",
                "destination": "Lahore",
                "source_point": { "latitude": 33.6844, "longitude": 73.0479 },
                "destination_point": { "latitude": 31.5204, "longitude": 74.3587 },
                "total_amount": "1400.00",
                "booking_status": 1,
                "reason": null,
                "payment_mode": 1,
                "ride": 10,
                "customer": 5
              },
              "errors": null
            }
        """.trimIndent()

        val parsedResponse = json.decodeFromString<CreateBookingApiResponseDto>(responseJson)
        val data = parsedResponse.data
        assertNotNull(data)
        assertEquals(12, data.id)
        assertEquals(10, data.ride)
        assertEquals(5, data.customer)
        assertEquals("1400.00", data.totalAmount)
        assertEquals(1, data.bookingStatus)

        val domain = data.toDomain()
        assertEquals("12", domain.id)
        assertEquals("10", domain.rideId)
        assertEquals("Islamabad", domain.origin)
        assertEquals("Lahore", domain.destination)
        assertEquals(1400, domain.totalFare)
        assertEquals("Pending", domain.status)
        assertEquals("87C6", domain.boardingPin)
    }

    @Test
    fun retrieveBookingApiResponseSerialization() {
        val jsonString = """
            {
              "data": {
                "id": 88,
                "source_point": { "latitude": 28.6139, "longitude": 77.2090 },
                "destination_point": { "latitude": 27.1767, "longitude": 78.0081 },
                "ride": {
                  "id": 105,
                  "driver": {
                    "id": 2,
                    "name": "Rajesh Kumar",
                    "email": "rajesh@example.com",
                    "profile_image": "https://example.com/avatar.jpg"
                  },
                  "vehicle": {
                    "id": 3,
                    "uuid": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
                    "plate_number": "DL 01 AB 1234",
                    "seats_capacity": 4,
                    "name": "Honda City",
                    "has_roof_rack": true,
                    "driver": 2
                  },
                  "source": "Delhi",
                  "destination": "Agra",
                  "start_time": "2026-10-04T08:00:00Z",
                  "end_time": "2026-10-04T11:00:00Z",
                  "price_per_seat": "450",
                  "available_seats": 2,
                  "allow_full_vehicle": true,
                  "whole_car_price": "1800",
                  "auto_accept_booking": true
                },
                "uuid": "4fa85f64-5717-4562-b3fc-2c963f66af99",
                "seats_booked": 2,
                "booking_type": 1,
                "seat_type": 1,
                "source": "Delhi",
                "destination": "Agra",
                "total_amount": "900.00",
                "booking_status": 2,
                "reason": null,
                "payment_mode": 1,
                "customer": 10
              },
              "errors": null
            }
        """.trimIndent()

        val parsed = json.decodeFromString<RetrieveBookingApiResponseDto>(jsonString)
        val data = parsed.data
        assertNotNull(data)
        assertEquals(88, data.id)
        val ride = data.ride
        assertNotNull(ride)
        assertEquals("Honda City", ride.vehicle?.name)
        assertEquals(2, data.bookingStatus)

        val domain = data.toDomain()
        assertEquals("88", domain.id)
        assertEquals("105", domain.rideId)
        assertEquals("Delhi", domain.origin)
        assertEquals("Agra", domain.destination)
        assertEquals("Rajesh Kumar", domain.driverName)
        assertEquals("Confirmed", domain.status)
        assertEquals("AF99", domain.boardingPin)
        assertEquals(900, domain.totalFare)
        assertEquals("Honda City • DL 01 AB 1234", domain.vehicleName)
    }

    @Test
    fun customerUpdateBookingInputSerialization() {
        val input = CustomerUpdateBookingInputDto(bookingStatus = 4, reason = "Plans changed")
        val jsonStr = json.encodeToString(input)
        assertTrue(jsonStr.contains("\"booking_status\":4"))
        assertTrue(jsonStr.contains("\"reason\":\"Plans changed\""))
    }

    @Test
    fun driverUpdateBookingInputSerialization() {
        val acceptInput = DriverUpdateBookingInputDto(bookingStatus = 2)
        val acceptJson = json.encodeToString(acceptInput)
        assertTrue(acceptJson.contains("\"booking_status\":2"))

        val rejectInput = DriverUpdateBookingInputDto(bookingStatus = 3, reason = "Vehicle full")
        val rejectJson = json.encodeToString(rejectInput)
        assertTrue(rejectJson.contains("\"booking_status\":3"))
        assertTrue(rejectJson.contains("\"reason\":\"Vehicle full\""))
    }

    @Test
    fun driverRideBookingsApiResponseSerialization() {
        val jsonString = """
            {
              "data": [
                {
                  "id": 99,
                  "source_point": { "latitude": 28.6139, "longitude": 77.2090 },
                  "destination_point": { "latitude": 27.1767, "longitude": 78.0081 },
                  "customer": {
                    "id": 5,
                    "name": "Pooja Hegde",
                    "email": "pooja@example.com",
                    "profile_image": null
                  },
                  "uuid": "9fa85f64-5717-4562-b3fc-2c963f66af11",
                  "seats_booked": 2,
                  "booking_type": 1,
                  "seat_type": 1,
                  "source": "Delhi ISBT",
                  "destination": "Agra Fort",
                  "total_amount": "800.00",
                  "booking_status": 2,
                  "reason": null,
                  "payment_mode": 1,
                  "ride": 105
                }
              ],
              "errors": null
            }
        """.trimIndent()

        val parsed = json.decodeFromString<DriverRideBookingsApiResponseDto>(jsonString)
        assertEquals(1, parsed.data.size)
        val item = parsed.data[0]
        assertEquals(99, item.id)
        assertEquals("Delhi ISBT", item.source)
        assertEquals("Agra Fort", item.destination)
        assertEquals(2, item.seatsBooked)
        assertEquals(2, item.bookingStatus)

        val passenger = item.toPassengerEntry()
        assertEquals("99", passenger.id)
        assertEquals("Pooja Hegde", passenger.name)
        assertEquals("Delhi ISBT", passenger.boardingStop)
        assertEquals(2, passenger.seats)
        assertEquals(800, passenger.totalFare)
    }

    @Test
    fun inboxResponseDtoSerializationAndMapping() {
        val jsonString = """
            {
              "data": [
                {
                  "id": 12,
                  "text": "Hey, I will be waiting at the metro station",
                  "date_created": "2026-10-09T04:34:25.280Z",
                  "is_read": false,
                  "user": {
                    "id": 101,
                    "name": "Aman Sharma",
                    "profile_image": "https://example.com/avatar.jpg"
                  },
                  "ride": {
                    "id": 55,
                    "source": "Delhi",
                    "destination": "Noida",
                    "start_time": "2026-10-09T08:00:00Z",
                    "end_time": "2026-10-09T12:00:00Z"
                  }
                }
              ],
              "errors": null
            }
        """.trimIndent()

        val parsed = json.decodeFromString<InboxResponseDto>(jsonString)
        assertNotNull(parsed.data)
        assertEquals(1, parsed.data.size)
        val item = parsed.data[0]
        assertEquals(12, item.id)
        assertEquals("Hey, I will be waiting at the metro station", item.text)
        assertEquals(false, item.isRead)
        assertEquals(101, item.user?.id)
        assertEquals("Aman Sharma", item.user?.name)
        assertEquals(55, item.ride?.id)
        assertEquals("Delhi", item.ride?.source)
        assertEquals("Noida", item.ride?.destination)

        val conv = item.toConversationItem()
        assertEquals("chat_55_101", conv.id)
        assertEquals("Aman Sharma", conv.participantName)
        assertEquals("https://example.com/avatar.jpg", conv.avatarUrl)
        assertEquals("Delhi → Noida", conv.route)
        assertEquals("Hey, I will be waiting at the metro station", conv.lastMessage)
        assertTrue(conv.isUnread)
        assertEquals(55, conv.rideId)
        assertEquals(101, conv.userId)
        assertEquals("2026-10-09T12:00:00Z", conv.rideEndTime)
        assertTrue(!isRideChatArchived(conv.rideEndTime, now = kotlinx.datetime.Instant.parse("2026-10-10T11:00:00Z")))
        assertTrue(isRideChatArchived(conv.rideEndTime, now = kotlinx.datetime.Instant.parse("2026-10-10T13:00:00Z")))
        assertTrue(!isRideChatArchived(null))
    }

    @Test
    fun createMessageDtoSerializationAndMapping() {
        val inputDto = CreateMessageInputDto(
            receiver = 42,
            ride = 88,
            text = "Are you reaching on time?"
        )
        val encodedJson = json.encodeToString(inputDto)
        assertTrue(encodedJson.contains("\"receiver\":42"))
        assertTrue(encodedJson.contains("\"ride\":88"))
        assertTrue(encodedJson.contains("\"text\":\"Are you reaching on time?\""))

        val responseJson = """
            {
              "data": {
                "id": 999,
                "ride": 88,
                "sender": 10,
                "receiver": 42,
                "text": "Are you reaching on time?",
                "is_read": false,
                "date_created": "2026-10-09T05:08:29.122Z"
              },
              "errors": null
            }
        """.trimIndent()

        val parsed = json.decodeFromString<CreateMessageResponseDto>(responseJson)
        assertNotNull(parsed.data)
        val data = parsed.data
        assertEquals(999, data.id)
        assertEquals(88, data.ride)
        assertEquals(10, data.sender)
        assertEquals(42, data.receiver)
        assertEquals("Are you reaching on time?", data.text)

        val chatMsg = data.toChatMessage(isFromMe = true)
        assertEquals("999", chatMsg.id)
        assertEquals("Are you reaching on time?", chatMsg.text)
        assertTrue(chatMsg.isFromMe)
    }

    @Test
    fun chatHistoryDtoSerializationAndMapping() {
        val historyJson = """
            {
              "data": [
                {
                  "id": 1,
                  "ride": 88,
                  "sender": 42,
                  "receiver": 10,
                  "text": "Where are you waiting?",
                  "is_read": true,
                  "date_created": "2026-10-09T05:20:36.429Z"
                },
                {
                  "id": 2,
                  "ride": 88,
                  "sender": 10,
                  "receiver": 42,
                  "text": "Near Platform 1",
                  "is_read": true,
                  "date_created": "2026-10-09T05:21:00.000Z"
                }
              ],
              "errors": null
            }
        """.trimIndent()

        val parsed = json.decodeFromString<ChatHistoryResponseDto>(historyJson)
        assertNotNull(parsed.data)
        assertEquals(2, parsed.data.size)

        val msg1 = parsed.data[0].toChatMessage(otherUserId = 42)
        assertEquals("1", msg1.id)
        assertEquals("Where are you waiting?", msg1.text)
        assertEquals(false, msg1.isFromMe) // From the other user (42)

        val msg2 = parsed.data[1].toChatMessage(otherUserId = 42)
        assertEquals("2", msg2.id)
        assertEquals("Near Platform 1", msg2.text)
        assertEquals(true, msg2.isFromMe) // From logged in user (10 != 42)
    }

    @Test
    fun listCustomerBookingsApiResponseDtoDeserializationWithBackendJson() {
        val backendJson = """
            {"data":[{"id":3,"source_point":{"latitude":28.838164,"longitude":78.242181},"destination_point":{"latitude":28.704059,"longitude":77.10249},"ride":{"id":24008,"driver":{"id":33,"name":"xyz","email":"xyz143@gmail.com","phone_number":"+919999996358","profile_image":"/media/profile_image/profile_1lclRBj.jpg"},"vehicle":{"id":32,"uuid":"07a54f4e-37b0-4b9d-8730-752c49bf10f4","plate_number":"UP20BK6788","seats_capacity":4,"name":"Toyota Camry","has_roof_rack":false,"driver":33},"source":"Chandpur","destination":"Dehli","start_time":"2026-10-16T20:00:00+05:30","end_time":"2026-10-16T23:28:00+05:30","price_per_seat":"250.00","available_seats":3,"allow_full_vehicle":true,"whole_car_price":"2500.00","auto_accept_booking":true,"status":2,"front_seat_is_available":true,"source_point":{"latitude":29.135516,"longitude":78.267548},"destination_point":{"latitude":28.704059,"longitude":77.10249},"additional_data":{"has_roof_rack":true}},"uuid":"c1bde366-7de7-4953-8fa1-110cad99ba1b","seats_booked":3,"booking_type":1,"seat_type":1,"source":"Gajraula","destination":"Dehli","total_amount":"900.00","booking_status":4,"reason":null,"payment_mode":1,"customer":27}],"errors":null,"next_page":null,"previous_page":null,"total":1}
        """.trimIndent()

        val parsed = json.decodeFromString<ListCustomerBookingsApiResponseDto>(backendJson)
        assertEquals(1, parsed.data.size)
        val bookingItem = parsed.data[0]
        assertEquals(3, bookingItem.id)
        assertEquals("c1bde366-7de7-4953-8fa1-110cad99ba1b", bookingItem.uuid)
        assertEquals("Gajraula", bookingItem.source)
        assertEquals("Dehli", bookingItem.destination)
        assertEquals("900.00", bookingItem.totalAmount)
        assertEquals(4, bookingItem.bookingStatus)

        val domain = bookingItem.toDomain()
        assertEquals("3", domain.id)
        assertEquals("24008", domain.rideId)
        assertEquals("Gajraula", domain.origin)
        assertEquals("Dehli", domain.destination)
        assertEquals("xyz", domain.driverName)
        assertTrue(domain.vehicleName.contains("Toyota Camry"))
        assertTrue(domain.vehicleName.contains("UP20BK6788"))
        assertEquals(3, domain.seatsBooked)
        assertEquals(900, domain.totalFare)
        assertEquals("Cancelled", domain.status)
        assertEquals("BA1B", domain.boardingPin)
        assertNotNull(domain.driverAvatar)
        assertTrue(domain.driverAvatar.contains("profile_1lclRBj.jpg"))
    }

    @Test
    fun driverRideBookingsApiResponseDtoDeserializationWithBackendJson() {
        val backendJson = """
            {
                "data": [
                    {
                        "id": 2,
                        "source_point": {
                            "latitude": 29.057646,
                            "longitude": 78.625687
                        },
                        "destination_point": {
                            "latitude": 28.556143,
                            "longitude": 77.099962
                        },
                        "customer": {
                            "id": 35,
                            "name": "faisal",
                            "email": "faisalkhan82612@gmail.com",
                            "phone_number": "+919045383489",
                            "profile_image": "/media/profile_image/profile_GkgVNhP.jpg"
                        },
                        "uuid": "6013e5ff-e079-4001-b050-42d946dfabc9",
                        "seats_booked": 1,
                        "booking_type": 1,
                        "seat_type": 1,
                        "source": "Kanth",
                        "destination": "Delhi",
                        "total_amount": "550.00",
                        "booking_status": 1,
                        "reason": null,
                        "payment_mode": 1,
                        "ride": 24007
                    },
                    {
                        "id": 1,
                        "source_point": {
                            "latitude": 29.057646,
                            "longitude": 78.625687
                        },
                        "destination_point": {
                            "latitude": 28.704059,
                            "longitude": 77.10249
                        },
                        "customer": {
                            "id": 33,
                            "name": "xyz",
                            "email": "xyz143@gmail.com",
                            "phone_number": "+919999996358",
                            "profile_image": "/media/profile_image/profile_1lclRBj.jpg"
                        },
                        "uuid": "9605f263-9257-4fd3-a394-dd1d7a9b7e55",
                        "seats_booked": 1,
                        "booking_type": 1,
                        "seat_type": 2,
                        "source": "Kanth",
                        "destination": "Delhi",
                        "total_amount": "530.00",
                        "booking_status": 1,
                        "reason": null,
                        "payment_mode": 1,
                        "ride": 24007
                    }
                ],
                "errors": null
            }
        """.trimIndent()

        val parsed = json.decodeFromString<DriverRideBookingsApiResponseDto>(backendJson)
        assertEquals(2, parsed.data.size)

        val item1 = parsed.data[0]
        assertEquals(2, item1.id)
        assertEquals("550.00", item1.totalAmount)
        assertEquals(1, item1.bookingStatus)

        val passenger1 = item1.toPassengerEntry()
        assertEquals("2", passenger1.id)
        assertEquals("faisal", passenger1.name)
        assertEquals("Kanth", passenger1.boardingStop)
        assertEquals("Delhi", passenger1.destination)
        assertEquals(1, passenger1.seats)
        assertEquals(550, passenger1.totalFare)
        assertEquals("+919045383489", passenger1.phone)
        assertEquals(1, passenger1.bookingStatus)
        assertEquals("Pending", passenger1.status)
        assertEquals(35, passenger1.customerId)
        assertEquals(24007, passenger1.rideId)
        assertNotNull(passenger1.avatar)
        assertTrue(passenger1.avatar.contains("profile_GkgVNhP.jpg"))

        val item2 = parsed.data[1]
        val passenger2 = item2.toPassengerEntry()
        assertEquals("1", passenger2.id)
        assertEquals("xyz", passenger2.name)
        assertEquals("+919999996358", passenger2.phone)
        assertEquals(530, passenger2.totalFare)
        assertEquals(33, passenger2.customerId)
        assertEquals(24007, passenger2.rideId)
    }

    @Test
    fun testLenientIntMessagingSerialization() {
        // Test with string numbers and nested object for sender/receiver
        val historyWithVariedTypesJson = """
            {
              "data": [
                {
                  "id": 101,
                  "ride": "88",
                  "sender": {"id": 42, "name": "Driver"},
                  "receiver": "10",
                  "text": "Hello via object/string format",
                  "is_read": false,
                  "date_created": "2026-10-16T12:00:00Z"
                }
              ],
              "errors": null
            }
        """.trimIndent()

        val parsed = json.decodeFromString<ChatHistoryResponseDto>(historyWithVariedTypesJson)
        assertNotNull(parsed.data)
        assertEquals(1, parsed.data.size)
        val msg = parsed.data[0]
        assertEquals(88, msg.ride)
        assertEquals(42, msg.sender)
        assertEquals(10, msg.receiver)
        assertEquals("Hello via object/string format", msg.text)

        val chatMsg = msg.toChatMessage(otherUserId = 42)
        assertEquals(false, chatMsg.isFromMe)
        assertEquals("Hello via object/string format", chatMsg.text)
    }

    @Test
    fun testLenientFrontSeatApiValues() {
        val jsonWithNumericFrontSeat = """
            {
              "id": 777,
              "source": "Delhi",
              "destination": "Agra",
              "front_seat_is_available": 1,
              "front_seat_price": "100.00",
              "seat_options": [
                {
                  "seat_type": 2,
                  "additional_price": "100.00"
                }
              ]
            }
        """.trimIndent()

        val parsed = json.decodeFromString<CreateRideDetailOutputDto>(jsonWithNumericFrontSeat)
        val published = parsed.toPublishedRideModel()
        assertEquals(true, published.frontSeatIsAvailable)
        assertEquals(100, published.frontSeatPrice)

        val jsonNormalSeatOnly = """
            {
              "id": 779,
              "source": "Delhi",
              "destination": "Agra",
              "status": 4,
              "seat_options": [
                {
                  "seat_type": 1,
                  "additional_price": "0.00"
                }
              ]
            }
        """.trimIndent()
        val parsedNormalOnly = json.decodeFromString<CreateRideDetailOutputDto>(jsonNormalSeatOnly).toPublishedRideModel()
        assertEquals(false, parsedNormalOnly.frontSeatIsAvailable)
        assertEquals("Completed", parsedNormalOnly.status)

        val jsonWithFalseFrontSeat = """
            {
              "id": 778,
              "source": "Delhi",
              "destination": "Agra",
              "front_seat_is_available": 0,
              "front_seat_price": 0,
              "seat_options": []
            }
        """.trimIndent()

        val parsedFalse = json.decodeFromString<CreateRideDetailOutputDto>(jsonWithFalseFrontSeat)
        val publishedFalse = parsedFalse.toPublishedRideModel()
        assertEquals(false, publishedFalse.frontSeatIsAvailable)
        assertEquals(0, publishedFalse.frontSeatPrice)
    }

    @Test
    fun testPickupStopPricesConsistencyAcrossSearchAndRideDetails() {
        val searchJson = """
            {
              "data": [
                {
                  "id": 999,
                  "source": "Seohara",
                  "destination": "Delhi",
                  "price_per_seat": "600",
                  "available_seats": 4,
                  "stops": [
                    {
                      "location": "Noorpur",
                      "price_per_seat": 500
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val parsed = json.decodeFromString<SearchRidesApiResponseDto>(searchJson)
        val searchItem = parsed.data[0].toSearchRideItem()

        assertEquals(600, searchItem.price)
        assertEquals(3, searchItem.routeLocations.size)
        assertEquals(600, searchItem.destinationPrices["Seohara"])
        assertEquals(500, searchItem.destinationPrices["Noorpur"])
        assertEquals(500, searchItem.routeLocations[1].pricePerSeat)

        // Boarding at Origin (Seohara): ₹600 per seat, ₹1200 for 2 seats
        val originPrice = com.juko.app.core.model.RouteHelper.calculateRidePrice(
            routeLocations = searchItem.routeLocations,
            selectedPickupIndex = 0,
            baseFullPrice = searchItem.price,
            destinationPrices = searchItem.destinationPrices
        )
        assertEquals(600, originPrice)
        assertEquals(1200, originPrice * 2)

        // Boarding at intermediate stop (Noorpur): ₹500 per seat, ₹1000 for 2 seats
        val stopPrice = com.juko.app.core.model.RouteHelper.calculateRidePrice(
            routeLocations = searchItem.routeLocations,
            selectedPickupIndex = 1,
            baseFullPrice = searchItem.price,
            destinationPrices = searchItem.destinationPrices
        )
        assertEquals(500, stopPrice)
        assertEquals(1000, stopPrice * 2)
    }

    @Test
    fun testRetrieveRideOutputDtoMapsExactStopPrices() {
        val retrieveJson = """
            {
              "id": 1001,
              "source": "Seohara",
              "destination": "Delhi",
              "price_per_seat": "600",
              "available_seats": 4,
              "stops": [
                {
                  "id": 1,
                  "location": "Noorpur",
                  "price_per_seat": "500.00"
                }
              ]
            }
        """.trimIndent()

        val outputDto = json.decodeFromString<CreateRideDetailOutputDto>(retrieveJson)
        val published = outputDto.toPublishedRideModel()

        assertEquals(600, published.pricePerSeat)
        assertEquals(600, published.destinationPrices["Seohara"])
        assertEquals(500, published.destinationPrices["Noorpur"])
        assertEquals(500, published.routeLocations[1].pricePerSeat)

        val stopPrice = com.juko.app.core.model.RouteHelper.calculateRidePrice(
            routeLocations = published.routeLocations,
            selectedPickupIndex = 1,
            baseFullPrice = published.pricePerSeat,
            destinationPrices = published.destinationPrices
        )
        assertEquals(500, stopPrice)
        assertEquals(1000, stopPrice * 2)
    }

    @Test
    fun tokenRefreshResponseDtoDeserializesWithObjectErrorsWithoutCrashing() {
        // Django SimpleJWT error response shape
        val errorJson = """
            {
                "detail": "Token is invalid or expired",
                "code": "token_not_valid",
                "errors": {
                    "detail": "Token is invalid or expired",
                    "code": "token_not_valid"
                }
            }
        """.trimIndent()

        val decoded = json.decodeFromString<TokenRefreshResponseDto>(errorJson)
        val formatted = formatErrorElement(decoded.errors)
        assertEquals("Token is invalid or expired", formatted)
    }

    @Test
    fun tokenRefreshResponseDtoDeserializesWithStringErrors() {
        val errorJson = """
            {
                "data": null,
                "errors": "Refresh token expired"
            }
        """.trimIndent()

        val decoded = json.decodeFromString<TokenRefreshResponseDto>(errorJson)
        val formatted = formatErrorElement(decoded.errors)
        assertEquals("Refresh token expired", formatted)
    }

    @Test
    fun tokenRefreshResponseDtoDeserializesSuccessPayload() {
        val successJson = """
            {
                "data": {
                    "access_token": "new_access_token_abc",
                    "refresh_token": "new_refresh_token_xyz"
                },
                "errors": null
            }
        """.trimIndent()

        val decoded = json.decodeFromString<TokenRefreshResponseDto>(successJson)
        assertNotNull(decoded.data)
        assertEquals("new_access_token_abc", decoded.data?.accessToken)
        assertEquals("new_refresh_token_xyz", decoded.data?.refreshToken)
        assertEquals(null, decoded.errors)
    }

    @Test
    fun changePasswordRequestDtoSerializesCorrectly() {
        val dto = ChangePasswordRequestDto(
            currentPassword = "OldPassword123!",
            newPassword = "NewPassword123!",
            confirmPassword = "NewPassword123!"
        )
        val encoded = json.encodeToString(dto)
        assertTrue(encoded.contains("\"current_password\":\"OldPassword123!\""))
        assertTrue(encoded.contains("\"new_password\":\"NewPassword123!\""))
        assertTrue(encoded.contains("\"confirm_password\":\"NewPassword123!\""))
    }

    @Test
    fun changePasswordResponseDtoDeserializesCorrectly() {
        val successJson = """
            {
                "data": "Password changed successfully.",
                "errors": null
            }
        """.trimIndent()
        val decoded = json.decodeFromString<ChangePasswordResponseDto>(successJson)
        assertNotNull(decoded.data)
        assertEquals(null, decoded.errors)
    }

    @Test
    fun rideStopInputSerializesPriceAsDecimalStringAndBookingReasonObjectDeserializes() {
        val stopInput = CreateRideStopInputDto(
            location = "Noorpur",
            latitude = "29.150000",
            longitude = "78.410000",
            sequence = 0,
            estimatedPickupTime = "2026-10-18T09:00:00Z",
            pricePerSeat = formatDecimalPrice(150)
        )
        val encoded = json.encodeToString(stopInput)
        assertTrue(encoded.contains("\"price_per_seat\":\"150.00\""), "Expected decimal string in: $encoded")

        val cancelledBookingsJson = """
            {
              "data": [
                {
                  "id": 44,
                  "uuid": "c1bde366-7de7-4953-8fa1-110cad99ba1b",
                  "seats_booked": 2,
                  "booking_type": 1,
                  "seat_type": 1,
                  "source": "Chandpur",
                  "destination": "Delhi",
                  "total_amount": "500.00",
                  "booking_status": 4,
                  "reason": {"action": "cancelled", "cancelled_by": "driver"},
                  "payment_mode": 1
                }
              ],
              "errors": null
            }
        """.trimIndent()
        val parsed = json.decodeFromString<ListCustomerBookingsApiResponseDto>(cancelledBookingsJson)
        assertEquals(1, parsed.data.size)
        assertEquals(4, parsed.data[0].bookingStatus)
        assertEquals("Cancelled", parsed.data[0].toDomain().status)

        val cancelledRideFallbackJson = """
            {
              "data": {
                "id": 45,
                "uuid": "d1bde366-7de7-4953-8fa1-110cad99ba1c",
                "seats_booked": 1,
                "source": "Chandpur",
                "destination": "Delhi",
                "total_amount": "250.00",
                "booking_status": null,
                "reason": {"action": "cancelled"},
                "ride": {
                  "id": 305,
                  "source": "Chandpur",
                  "destination": "Delhi",
                  "status": 5
                }
              },
              "errors": null
            }
        """.trimIndent()
        val parsedSingle = json.decodeFromString<RetrieveBookingApiResponseDto>(cancelledRideFallbackJson)
        assertNotNull(parsedSingle.data)
        assertEquals("Cancelled", parsedSingle.data!!.toDomain().status)
    }

    @Test
    fun createBookingInputIncludesRideStopOnlyWhenSetAndSearchPreservesStopIds() {
        val prodJson = com.juko.app.core.network.createJson()
        val stopBooking = CreateBookingInputDto(
            ride = 105,
            bookingType = 1,
            seats = listOf(BookingSeatItemDto(seatType = 1, count = 1)),
            source = "Chandpur",
            destination = "Delhi",
            pickupLatitude = "29.1369",
            pickupLongitude = "78.2683",
            destinationLatitude = "28.6139",
            destinationLongitude = "77.2090",
            rideStop = 43
        )
        val stopJson = prodJson.encodeToString(stopBooking)
        assertTrue(stopJson.contains("\"ride_stop\":43"), "Expected ride_stop=43 in: $stopJson")

        val wholeCarBooking = stopBooking.copy(bookingType = 2, rideStop = null)
        val wholeCarJson = prodJson.encodeToString(wholeCarBooking)
        assertTrue(!wholeCarJson.contains("ride_stop"), "Whole car / null ride_stop should be omitted in: $wholeCarJson")

        val searchJson = """
            {
              "data": [
                {
                  "id": 105,
                  "source": "Seohara",
                  "destination": "Delhi",
                  "price_per_seat": "450.00",
                  "available_seats": 3,
                  "stops": [
                    { "id": 42, "location": "Noorpur", "sequence": 0, "price_per_seat": "380.00" },
                    { "id": 43, "location": "Chandpur", "sequence": 1, "price_per_seat": "320.00" }
                  ]
                }
              ]
            }
        """.trimIndent()
        val searchItem = prodJson.decodeFromString<SearchRidesApiResponseDto>(searchJson).data.single().toSearchRideItem()
        assertEquals(null, searchItem.routeLocations.first().backendStopId)
        assertEquals(42, searchItem.routeLocations[1].backendStopId)
        assertEquals(43, searchItem.routeLocations[2].backendStopId)
        assertEquals(320, searchItem.routeLocations[2].pricePerSeat)
        assertEquals(null, searchItem.routeLocations.last().backendStopId)
    }

    @Test
    fun createRideStopInputDtoOmitsNullIdAndEncodesPresentId() {
        val prodJson = createJson()
        val existingStop = CreateRideStopInputDto(
            id = 42,
            location = "Noorpur",
            latitude = "29.1528",
            longitude = "78.4146",
            sequence = 0,
            pricePerSeat = "380.00"
        )
        val existingJson = prodJson.encodeToString(existingStop)
        assertTrue(existingJson.contains("\"id\":42"), "Expected id=42 in: $existingJson")

        val newStop = existingStop.copy(id = null)
        val newJson = prodJson.encodeToString(newStop)
        assertTrue(!newJson.contains("\"id\""), "Null id should be omitted in: $newJson")
    }

    @Test
    fun bookingStatusUnknownAndBlankUuidPinFallback() {
        assertEquals("Pending", 1.toBookingStatusString())
        assertEquals("Confirmed", 2.toBookingStatusString())
        assertEquals("Rejected", 3.toBookingStatusString())
        assertEquals("Cancelled", 4.toBookingStatusString())
        assertEquals("Unknown", (null as Int?).toBookingStatusString())
        assertEquals("Unknown", 0.toBookingStatusString())
        assertEquals("Unknown", 99.toBookingStatusString())

        val detail = BookingDetailOutputDto(
            id = 7,
            uuid = "",
            seatsBooked = 1,
            source = "Seohara",
            destination = "Delhi",
            totalAmount = "450.00",
            bookingStatus = null,
            ride = 105
        ).toDomain()
        assertEquals("", detail.boardingPin)
        assertEquals("Unknown", detail.status)
    }
}
