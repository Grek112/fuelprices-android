package com.example.degvielascenas

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.DELETE

interface StationApi {

    @PUT("api/admin/stations/{stationId}/fuels/{stationFuelId}/price")
    suspend fun adminCorrectPrice(
        @Path("stationId") stationId: Long,
        @Path("stationFuelId") stationFuelId: Long,
        @Body request: AdminPriceCorrection
    )


    @GET("api/admin/catalog/fuel-types")
    suspend fun catalogFuelTypes(): List<FuelTypeDto>
    @POST("api/admin/catalog/stations")
    suspend fun catalogCreateStation(@Body request: CatalogStationInput): StationDto
    @PUT("api/admin/catalog/stations/{id}")
    suspend fun catalogEditStation(@Path("id") id: Long, @Body request: CatalogStationInput): StationDto
    @GET("api/admin/catalog/stations/{id}/offers")
    suspend fun catalogStationOffers(@Path("id") id: Long): List<AdminStationOffer>
    @POST("api/admin/catalog/stations/{id}/offers")
    suspend fun catalogAddOffer(@Path("id") id: Long, @Body request: AdminOfferCreate)
    @PUT("api/admin/catalog/stations/{id}/offers/{offerId}/active")
    suspend fun catalogSetOfferActive(@Path("id") id: Long, @Path("offerId") offerId: Long,
        @Body request: AdminOfferStatus)
    @GET("api/admin/catalog/promotions")
    suspend fun catalogPromotions(): List<PromotionDto>
    @POST("api/admin/catalog/promotions")
    suspend fun catalogCreatePromotion(@Body request: CatalogPromotionInput)
    @PUT("api/admin/catalog/promotions/{id}")
    suspend fun catalogEditPromotion(@Path("id") id: Long, @Body request: CatalogPromotionInput)
    @DELETE("api/admin/catalog/promotions/{id}")
    suspend fun catalogDeletePromotion(@Path("id") id: Long)

    @GET("api/admin/users")
    suspend fun adminUsers(@retrofit2.http.Query("search") search: String, @retrofit2.http.Query("page") page: Int): AdminUserPage

    @POST("api/admin/users")
    suspend fun adminCreate(@Body request: AdminUserEdit)

    @PUT("api/admin/users/{id}")
    suspend fun adminUpdate(@Path("id") id: Long, @Body request: AdminUserEdit)

    @PUT("api/admin/users/{id}/role")
    suspend fun adminChangeRole(@Path("id") id: Long, @Body request: AdminRoleChange)

    @POST("api/admin/users/{id}/delete")
    suspend fun adminDeleteAccount(@Path("id") id: Long, @Body request: AdminDeleteRequest)


    @GET("api/admin/users/{id}/favorites")
    suspend fun adminFavorites(@Path("id") id: Long, @retrofit2.http.Query("page") page: Int): AdminFavoritePage

    @GET("api/admin/users/{id}/favorite-activity")
    suspend fun adminFavoriteActivity(@Path("id") id: Long, @retrofit2.http.Query("page") page: Int): AdminFavoritePage


    @GET("api/profile/price-history")
    suspend fun getProfilePriceHistory(
        @retrofit2.http.Query("mine") mine: Boolean = false,
        @retrofit2.http.Query("fuelCode") fuelCode: String = "",
        @retrofit2.http.Query("page") page: Int = 0,
        @retrofit2.http.Query("userId") userId: Long? = null
    ): ProfilePriceHistoryPage

    @GET("api/favorites")
    suspend fun getFavorites(): FavoritesDto

    @PUT("api/favorites/stations/{stationId}")
    suspend fun addFavoriteStation(@Path("stationId") stationId: Long)

    @DELETE("api/favorites/stations/{stationId}")
    suspend fun removeFavoriteStation(@Path("stationId") stationId: Long)

    @PUT("api/favorites/promotions/{promotionId}")
    suspend fun addFavoritePromotion(@Path("promotionId") promotionId: Long)

    @DELETE("api/favorites/promotions/{promotionId}")
    suspend fun removeFavoritePromotion(@Path("promotionId") promotionId: Long)

    @GET("api/stations")
    suspend fun getStations(): List<StationDto>

    @GET("api/stations/{stationId}/prices")
    suspend fun getStationPrices(
        @Path("stationId") stationId: Long
    ): List<CurrentPriceDto>

    @GET("api/stations/{stationId}/price-history")
    suspend fun getPriceHistory(
        @Path("stationId") stationId: Long,
        @retrofit2.http.Query("days") days: Int = 7,
        @retrofit2.http.Query("stationFuelId") stationFuelId: Long? = null
    ): List<PriceHistoryDto>

    @POST("api/station-fuels/{stationFuelId}/price")
    suspend fun updatePrice(
        @Path("stationFuelId") stationFuelId: Long,
        @Body request: PriceRequestDto
    ): CurrentPriceDto

    @GET("api/promotions/{id}/image")
    suspend fun promotionImage(@Path("id") id: Long): okhttp3.ResponseBody

    @GET("api/admin/catalog/promotions/{id}/image")
    suspend fun adminPromotionImage(@Path("id") id: Long): okhttp3.ResponseBody

    @GET("api/promotions")
    suspend fun getPromotions(): List<PromotionDto>

    @GET("api/stations/{stationId}/fuels")
    suspend fun getStationFuels(
        @Path("stationId") stationId: Long
    ): List<StationFuelDto>

}
