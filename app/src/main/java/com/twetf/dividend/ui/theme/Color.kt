package com.twetf.dividend.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Brand palette — Financial Green & Deep Ocean Blue
val FinancialGreen = Color(0xFF146C53)
val FinancialGreenLight = Color(0xFF2E8B6E)
val FinancialGreenDark = Color(0xFF0D4D3B)
val FinancialGreenContainer = Color(0xFFD5F0E5)
val OnFinancialGreenContainer = Color(0xFF002117)

val DeepOceanBlue = Color(0xFF154360)
val DeepOceanBlueLight = Color(0xFF29628A)
val DeepOceanBlueContainer = Color(0xFFD4E6F1)
val OnDeepOceanBlueContainer = Color(0xFF061E2E)

val WarmGold = Color(0xFFB8860B)
val WarmGoldBright = Color(0xFFFFCA28)
val WarmGoldContainer = Color(0xFFFFF8E1)
val WarmGoldContainerDark = Color(0xFF3E310B)
val OnWarmGoldContainer = Color(0xFF5A4000)

// Surfaces — Light (warm subtle slate-cream)
val SurfaceLight = Color(0xFFF6F8F7)
val SurfaceVariantLight = Color(0xFFE8EEEC)
val CardLight = Color(0xFFFFFFFF)
val OnSurfaceLight = Color(0xFF141D1A)
val OnSurfaceVariantLight = Color(0xFF50605B)
val OutlineLight = Color(0xFFC6D2CE)
val OutlineVariantLight = Color(0xFFE0E8E5)

// Surfaces — Dark (deep calm slate)
val SurfaceDark = Color(0xFF0E1513)
val SurfaceVariantDark = Color(0xFF1A2421)
val CardDark = Color(0xFF16201D)
val OnSurfaceDark = Color(0xFFE5ECE9)
val OnSurfaceVariantDark = Color(0xFF9EB0AA)
val OutlineDark = Color(0xFF33423D)
val OutlineVariantDark = Color(0xFF23302C)

// Taiwan stock market convention: RED = UP/GAIN, GREEN = DOWN/LOSS
val TwGainRedLight = Color(0xFFD32F2F)
val TwGainRedContainerLight = Color(0xFFFFEBEE)
val TwLossGreenLight = Color(0xFF2E7D32)
val TwLossGreenContainerLight = Color(0xFFE8F5E9)

val TwGainRedDark = Color(0xFFEF5350)
val TwGainRedContainerDark = Color(0xFF471C1C)
val TwLossGreenDark = Color(0xFF66BB6A)
val TwLossGreenContainerDark = Color(0xFF19381C)

// Hero card gradient stops
val HeroGradientStartLight = Color(0xFF123C56)
val HeroGradientEndLight = Color(0xFF146C53)
val HeroGradientStartDark = Color(0xFF0E2B3E)
val HeroGradientEndDark = Color(0xFF0F4C3A)

// Preset broker tag colors
val BrokerPresetColors = listOf(
    "#146C53", // 金融綠
    "#154360", // 深海藍
    "#C62828", // 磚紅
    "#6A1B9A", // 沉穩紫
    "#D84315", // 琥珀橘
    "#00838F", // 湖水青
    "#37474F", // 石墨灰
    "#AD1457"  // 梅紅
)

@Immutable
data class FinanceColors(
    val gain: Color,
    val gainContainer: Color,
    val loss: Color,
    val lossContainer: Color,
    val neutral: Color,
    val gold: Color,
    val goldContainer: Color,
    val onGoldContainer: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val confirmedBar: Color,
    val estimatedBar: Color,
    val cardSurface: Color
)

val LightFinanceColors = FinanceColors(
    gain = TwGainRedLight,
    gainContainer = TwGainRedContainerLight,
    loss = TwLossGreenLight,
    lossContainer = TwLossGreenContainerLight,
    neutral = Color(0xFF5F6F69),
    gold = WarmGold,
    goldContainer = WarmGoldContainer,
    onGoldContainer = OnWarmGoldContainer,
    heroStart = HeroGradientStartLight,
    heroEnd = HeroGradientEndLight,
    confirmedBar = Color(0xFF146C53),
    estimatedBar = Color(0xFF2E86AB),
    cardSurface = CardLight
)

val DarkFinanceColors = FinanceColors(
    gain = TwGainRedDark,
    gainContainer = TwGainRedContainerDark,
    loss = TwLossGreenDark,
    lossContainer = TwLossGreenContainerDark,
    neutral = Color(0xFF9EB0AA),
    gold = WarmGoldBright,
    goldContainer = WarmGoldContainerDark,
    onGoldContainer = WarmGoldBright,
    heroStart = HeroGradientStartDark,
    heroEnd = HeroGradientEndDark,
    confirmedBar = Color(0xFF4DB6AC),
    estimatedBar = Color(0xFF64B5F6),
    cardSurface = CardDark
)

val LocalFinanceColors = staticCompositionLocalOf { LightFinanceColors }
