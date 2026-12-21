package com.example.ui.components

/**
 * Visual rendering style for the animated vehicle badges on the Home dashboard.
 * - MATERIAL: Clean, simple rounded flat vector side profiles matching Material 3 expressive language.
 * - CINEMATIC: Dynamic 3/4 action view illustrations with motion speed lines and rich depth.
 * - REALISTIC: Detailed side profiles of the 4 realistic compact cars (Swift, Yaris, Auris, Colt).
 * - CAPY: Playful capybara drivers on cars or motorcycles.
 */
enum class CarBadgeStyle {
    MATERIAL,
    CINEMATIC,
    REALISTIC,
    CAPY
}

/**
 * Variant for the central capybara badge character when CAPY style is enabled.
 * - BABY: Extra cute, chubby baby capybara with sweet closed smiling eyes.
 * - ADULT: Calm, reference sitting capybara with classic posture and horizontal sleepy eyes.
 */
enum class CapyVariant {
    BABY,
    ADULT
}
