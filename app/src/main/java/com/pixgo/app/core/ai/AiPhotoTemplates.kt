package com.pixgo.app.core.ai

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.pixgo.app.R

/** Built-in editorial directions; never a substitute for actual model analysis. */
data class AiPhotoStyle(val id: String, @StringRes val title: Int, @StringRes val brief: Int, @DrawableRes val preview: Int)
data class AiPhotoCategory(val id: String, @StringRes val title: Int, val styles: List<AiPhotoStyle>)
object AiPhotoTemplates {
    val categories: List<AiPhotoCategory> = listOf(
        AiPhotoCategory("portrait", R.string.ai_category_portrait, listOf(
            AiPhotoStyle("portrait_airy", R.string.ai_style_portrait_airy, R.string.ai_style_portrait_airy_brief, R.drawable.ai_style_portrait_airy),
            AiPhotoStyle("portrait_film", R.string.ai_style_portrait_film, R.string.ai_style_portrait_film_brief, R.drawable.ai_style_portrait_film),
            AiPhotoStyle("portrait_cinematic", R.string.ai_style_portrait_cinematic, R.string.ai_style_portrait_cinematic_brief, R.drawable.ai_style_portrait_cinematic),
            AiPhotoStyle("portrait_french", R.string.ai_style_portrait_french, R.string.ai_style_portrait_french_brief, R.drawable.ai_style_portrait_french),
            AiPhotoStyle("portrait_editorial", R.string.ai_style_portrait_editorial, R.string.ai_style_portrait_editorial_brief, R.drawable.ai_style_portrait_editorial),
            AiPhotoStyle("portrait_mono", R.string.ai_style_portrait_mono, R.string.ai_style_portrait_mono_brief, R.drawable.ai_style_portrait_mono),
        )),
        AiPhotoCategory("wedding", R.string.ai_category_wedding, listOf(
            AiPhotoStyle("wedding_light", R.string.ai_style_wedding_light, R.string.ai_style_wedding_light_brief, R.drawable.ai_style_wedding_light),
            AiPhotoStyle("wedding_film", R.string.ai_style_wedding_film, R.string.ai_style_wedding_film_brief, R.drawable.ai_style_wedding_film),
            AiPhotoStyle("wedding_chinese", R.string.ai_style_wedding_chinese, R.string.ai_style_wedding_chinese_brief, R.drawable.ai_style_wedding_chinese),
            AiPhotoStyle("wedding_garden", R.string.ai_style_wedding_garden, R.string.ai_style_wedding_garden_brief, R.drawable.ai_style_wedding_garden),
            AiPhotoStyle("wedding_night", R.string.ai_style_wedding_night, R.string.ai_style_wedding_night_brief, R.drawable.ai_style_wedding_night),
            AiPhotoStyle("wedding_luxury", R.string.ai_style_wedding_luxury, R.string.ai_style_wedding_luxury_brief, R.drawable.ai_style_wedding_luxury),
        )),
        AiPhotoCategory("product", R.string.ai_category_product, listOf(
            AiPhotoStyle("product_white", R.string.ai_style_product_white, R.string.ai_style_product_white_brief, R.drawable.ai_style_product_white),
            AiPhotoStyle("product_studio", R.string.ai_style_product_studio, R.string.ai_style_product_studio_brief, R.drawable.ai_style_product_studio),
            AiPhotoStyle("product_premium", R.string.ai_style_product_premium, R.string.ai_style_product_premium_brief, R.drawable.ai_style_product_premium),
            AiPhotoStyle("product_lifestyle", R.string.ai_style_product_lifestyle, R.string.ai_style_product_lifestyle_brief, R.drawable.ai_style_product_lifestyle),
            AiPhotoStyle("product_fresh", R.string.ai_style_product_fresh, R.string.ai_style_product_fresh_brief, R.drawable.ai_style_product_fresh),
            AiPhotoStyle("product_tech", R.string.ai_style_product_tech, R.string.ai_style_product_tech_brief, R.drawable.ai_style_product_tech),
        )),
        AiPhotoCategory("food", R.string.ai_category_food, listOf(
            AiPhotoStyle("food_daylight", R.string.ai_style_food_daylight, R.string.ai_style_food_daylight_brief, R.drawable.ai_style_food_daylight),
            AiPhotoStyle("food_cafe", R.string.ai_style_food_cafe, R.string.ai_style_food_cafe_brief, R.drawable.ai_style_food_cafe),
            AiPhotoStyle("food_dark", R.string.ai_style_food_dark, R.string.ai_style_food_dark_brief, R.drawable.ai_style_food_dark),
            AiPhotoStyle("food_fresh", R.string.ai_style_food_fresh, R.string.ai_style_food_fresh_brief, R.drawable.ai_style_food_fresh),
            AiPhotoStyle("food_dessert", R.string.ai_style_food_dessert, R.string.ai_style_food_dessert_brief, R.drawable.ai_style_food_dessert),
            AiPhotoStyle("food_menu", R.string.ai_style_food_menu, R.string.ai_style_food_menu_brief, R.drawable.ai_style_food_menu),
        )),
        AiPhotoCategory("travel", R.string.ai_category_travel, listOf(
            AiPhotoStyle("travel_natural", R.string.ai_style_travel_natural, R.string.ai_style_travel_natural_brief, R.drawable.ai_style_travel_natural),
            AiPhotoStyle("travel_golden", R.string.ai_style_travel_golden, R.string.ai_style_travel_golden_brief, R.drawable.ai_style_travel_golden),
            AiPhotoStyle("travel_alpine", R.string.ai_style_travel_alpine, R.string.ai_style_travel_alpine_brief, R.drawable.ai_style_travel_alpine),
            AiPhotoStyle("travel_coast", R.string.ai_style_travel_coast, R.string.ai_style_travel_coast_brief, R.drawable.ai_style_travel_coast),
            AiPhotoStyle("travel_night", R.string.ai_style_travel_night, R.string.ai_style_travel_night_brief, R.drawable.ai_style_travel_night),
            AiPhotoStyle("travel_snow", R.string.ai_style_travel_snow, R.string.ai_style_travel_snow_brief, R.drawable.ai_style_travel_snow),
        )),
        AiPhotoCategory("business", R.string.ai_category_business, listOf(
            AiPhotoStyle("business_natural", R.string.ai_style_business_natural, R.string.ai_style_business_natural_brief, R.drawable.ai_style_business_natural),
            AiPhotoStyle("business_studio", R.string.ai_style_business_studio, R.string.ai_style_business_studio_brief, R.drawable.ai_style_business_studio),
            AiPhotoStyle("business_office", R.string.ai_style_business_office, R.string.ai_style_business_office_brief, R.drawable.ai_style_business_office),
            AiPhotoStyle("business_executive", R.string.ai_style_business_executive, R.string.ai_style_business_executive_brief, R.drawable.ai_style_business_executive),
            AiPhotoStyle("business_creative", R.string.ai_style_business_creative, R.string.ai_style_business_creative_brief, R.drawable.ai_style_business_creative),
            AiPhotoStyle("business_mono", R.string.ai_style_business_mono, R.string.ai_style_business_mono_brief, R.drawable.ai_style_business_mono),
        )),
        AiPhotoCategory("family", R.string.ai_category_family, listOf(
            AiPhotoStyle("family_soft", R.string.ai_style_family_soft, R.string.ai_style_family_soft_brief, R.drawable.ai_style_family_soft),
            AiPhotoStyle("family_home", R.string.ai_style_family_home, R.string.ai_style_family_home_brief, R.drawable.ai_style_family_home),
            AiPhotoStyle("family_outdoor", R.string.ai_style_family_outdoor, R.string.ai_style_family_outdoor_brief, R.drawable.ai_style_family_outdoor),
            AiPhotoStyle("family_milestone", R.string.ai_style_family_milestone, R.string.ai_style_family_milestone_brief, R.drawable.ai_style_family_milestone),
            AiPhotoStyle("family_festival", R.string.ai_style_family_festival, R.string.ai_style_family_festival_brief, R.drawable.ai_style_family_festival),
            AiPhotoStyle("family_film", R.string.ai_style_family_film, R.string.ai_style_family_film_brief, R.drawable.ai_style_family_film),
        )),
        AiPhotoCategory("interior", R.string.ai_category_interior, listOf(
            AiPhotoStyle("interior_clean", R.string.ai_style_interior_clean, R.string.ai_style_interior_clean_brief, R.drawable.ai_style_interior_clean),
            AiPhotoStyle("interior_warm", R.string.ai_style_interior_warm, R.string.ai_style_interior_warm_brief, R.drawable.ai_style_interior_warm),
            AiPhotoStyle("interior_hotel", R.string.ai_style_interior_hotel, R.string.ai_style_interior_hotel_brief, R.drawable.ai_style_interior_hotel),
            AiPhotoStyle("interior_minimal", R.string.ai_style_interior_minimal, R.string.ai_style_interior_minimal_brief, R.drawable.ai_style_interior_minimal),
            AiPhotoStyle("interior_exterior", R.string.ai_style_interior_exterior, R.string.ai_style_interior_exterior_brief, R.drawable.ai_style_interior_exterior),
            AiPhotoStyle("interior_twilight", R.string.ai_style_interior_twilight, R.string.ai_style_interior_twilight_brief, R.drawable.ai_style_interior_twilight),
        )),
        AiPhotoCategory("street", R.string.ai_category_street, listOf(
            AiPhotoStyle("street_true", R.string.ai_style_street_true, R.string.ai_style_street_true_brief, R.drawable.ai_style_street_true),
            AiPhotoStyle("street_film", R.string.ai_style_street_film, R.string.ai_style_street_film_brief, R.drawable.ai_style_street_film),
            AiPhotoStyle("street_contrast", R.string.ai_style_street_contrast, R.string.ai_style_street_contrast_brief, R.drawable.ai_style_street_contrast),
            AiPhotoStyle("street_mono", R.string.ai_style_street_mono, R.string.ai_style_street_mono_brief, R.drawable.ai_style_street_mono),
            AiPhotoStyle("street_night", R.string.ai_style_street_night, R.string.ai_style_street_night_brief, R.drawable.ai_style_street_night),
            AiPhotoStyle("street_retro", R.string.ai_style_street_retro, R.string.ai_style_street_retro_brief, R.drawable.ai_style_street_retro),
        )),
        AiPhotoCategory("action", R.string.ai_category_action, listOf(
            AiPhotoStyle("action_pet", R.string.ai_style_action_pet, R.string.ai_style_action_pet_brief, R.drawable.ai_style_action_pet),
            AiPhotoStyle("action_play", R.string.ai_style_action_play, R.string.ai_style_action_play_brief, R.drawable.ai_style_action_play),
            AiPhotoStyle("action_studio", R.string.ai_style_action_studio, R.string.ai_style_action_studio_brief, R.drawable.ai_style_action_studio),
            AiPhotoStyle("action_sport", R.string.ai_style_action_sport, R.string.ai_style_action_sport_brief, R.drawable.ai_style_action_sport),
            AiPhotoStyle("action_outdoor", R.string.ai_style_action_outdoor, R.string.ai_style_action_outdoor_brief, R.drawable.ai_style_action_outdoor),
            AiPhotoStyle("action_detail", R.string.ai_style_action_detail, R.string.ai_style_action_detail_brief, R.drawable.ai_style_action_detail),
        )),
    )
    fun style(id: String): AiPhotoStyle? = categories.asSequence().flatMap { it.styles.asSequence() }.firstOrNull { it.id == id }
    fun categoryFor(id: String): AiPhotoCategory? = categories.firstOrNull { category -> category.styles.any { it.id == id } }
}
