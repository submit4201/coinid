package com.example.numisedge.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.numisedge.data.db.ErrorManifestEntity

@Composable
fun RarityWarningScreen(
    obverseImage: Bitmap?,
    reverseImage: Bitmap?,
    errorDetails: ErrorManifestEntity,
    onSaveToCollection: (String) -> Unit,
    onBackToScan: () -> Unit,
    modifier: Modifier = Modifier
) {
    var folderName by remember { mutableStateOf("My Pocket Change Finder") }
    var selectedSide by remember { mutableStateOf("obverse") }
    var isEnhanced by remember { mutableStateOf(false) }

    val baseBitmap = if (selectedSide == "obverse") obverseImage else reverseImage
    val activeBitmap = remember(baseBitmap, isEnhanced) {
        if (isEnhanced && baseBitmap != null) {
            com.example.numisedge.cv.OpenCvBridge.enhanceCoinDetails(baseBitmap)
        } else {
            baseBitmap
        }
    }
    val scrollState = rememberScrollState()

    val isStandard = errorDetails.rarityTier <= 1 || errorDetails.errorType.contains("Standard")

    // Entrance Animation trigger
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        visible = true
    }

    // Glowing animation for text
    val infiniteTransition = rememberInfiniteTransition(label = "glow")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowAlpha"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0F172A), // Slate 900
                        Color(0xFF020617), // Slate 950
                        Color(0xFF1E1B4B)  // Indigo 950
                    )
                )
            )
            .verticalScroll(scrollState)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = tween(500)) + slideInVertically(initialOffsetY = { -40 })
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Header displaying year, denomination type, and mint mark
                val coinDescription = remember(errorDetails) {
                    if (errorDetails.year <= 0) {
                        "LINCOLN CENT"
                    } else {
                        "${errorDetails.year}-${errorDetails.mintMark} LINCOLN CENT"
                    }
                }

                Text(
                    text = coinDescription.uppercase(),
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 22.sp,
                    letterSpacing = 2.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp)
                )

                Text(
                    text = "USA • NUMISMATIC SPECIMEN AUDIT",
                    color = Color(0xFF00E5FF),
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 1.5.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                // High-Excitement Rarity or Standard Verification Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.03f))
                        .border(
                            1.dp,
                            if (isStandard) Color(0xFF00E676).copy(alpha = 0.2f) else Color(0xFFFF5252).copy(alpha = 0.2f),
                            RoundedCornerShape(16.dp)
                        )
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (isStandard) "SPECIMEN VERIFIED" else "RARITY WARNING!",
                            color = if (isStandard) Color(0xFF00E676) else Color(0xFFFF5252),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 28.sp,
                            letterSpacing = 1.5.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (isStandard) "Verified genuine standard variety matched with local database." else "High probability mint error flagged by Gemma Edge.",
                            color = Color.LightGray.copy(alpha = 0.8f),
                            textAlign = TextAlign.Center,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Tab Selector for Obverse / Reverse & Detail Booster
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selectedSide == "obverse") Color(0xFF00E5FF) else Color.Transparent)
                        .clickable { selectedSide = "obverse" }
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "Obverse (Front)",
                        color = if (selectedSide == "obverse") Color(0xFF0F172A) else Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selectedSide == "reverse") Color(0xFF00E5FF) else Color.Transparent)
                        .clickable { selectedSide = "reverse" }
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "Reverse (Back)",
                        color = if (selectedSide == "reverse") Color(0xFF0F172A) else Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // OpenCV Detail Booster Toggle Button
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isEnhanced) Color(0xFFFFB300).copy(alpha = 0.15f) else Color.White.copy(alpha = 0.03f))
                    .border(1.dp, if (isEnhanced) Color(0xFFFFB300) else Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                    .clickable { isEnhanced = !isEnhanced }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = if (isEnhanced) "🚀 OpenCV Detail Booster: ON" else "📷 OpenCV Detail Booster: OFF",
                    color = if (isEnhanced) Color(0xFFFFB300) else Color.LightGray,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 0.5.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Split-Screen Comparative Slider Box
        Text(
            text = "◀ Scanned Match | Pristine Catalog Sample ▶",
            color = Color(0xFF00E5FF).copy(alpha = glowAlpha),
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            modifier = Modifier.padding(bottom = 8.dp),
            letterSpacing = 1.sp
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .clip(RoundedCornerShape(20.dp))
                .border(2.dp, Color(0xFF00E5FF).copy(alpha = 0.3f), RoundedCornerShape(20.dp))
                .shadow(8.dp, RoundedCornerShape(20.dp))
        ) {
            ComparisonSlider(
                leftBitmap = activeBitmap,
                rightSampleRes = if (selectedSide == "obverse") {
                    com.example.numisedge.R.drawable.penny_obverse
                } else {
                    com.example.numisedge.R.drawable.penny_reverse
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // SQLite Data Metrics with Premium UI / Glassmorphism
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = tween(600)) + slideInVertically(initialOffsetY = { 40 })
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B).copy(alpha = 0.7f))
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = errorDetails.errorType,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Rarity Tier", color = Color.Gray, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(Color(0xFFFFD700), Color(0xFFFFA500))
                                            )
                                        )
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "${errorDetails.rarityTier}/10",
                                        color = Color.Black,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 15.sp
                                    )
                                }
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = if (isStandard) "Standard Catalog Value" else "Auction Market Value",
                                color = Color.Gray,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isStandard) "$${String.format("%.2f", errorDetails.auctionRangeMin)}" else "$${errorDetails.auctionRangeMin.toInt()} - $${errorDetails.auctionRangeMax.toInt()}",
                                color = Color(0xFF00E676),
                                fontWeight = FontWeight.Black,
                                fontSize = 22.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Key Focus Areas: ${errorDetails.focusArea}",
                        color = Color(0xFF00E5FF),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = errorDetails.details,
                        color = Color.LightGray.copy(alpha = 0.9f),
                        fontSize = 14.sp,
                        lineHeight = 22.sp
                    )
                }
            }
        }

        // Relevant Errors & Fun Facts Sections
        val relevantErrorsList = remember(errorDetails.relevantErrors) {
            errorDetails.relevantErrors.split("\n").filter { it.isNotBlank() }
        }
        val funFactsList = remember(errorDetails.funFacts) {
            errorDetails.funFacts.split("\n").filter { it.isNotBlank() }
        }

        if (relevantErrorsList.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color(0xFF00E5FF).copy(alpha = 0.15f), RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B).copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "🔍 OTHER VARIETIES FOR ${errorDetails.year}-${errorDetails.mintMark}",
                        color = Color(0xFF00E5FF),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    relevantErrorsList.forEach { err ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF00E5FF))
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = err,
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        if (funFactsList.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color(0xFFFFB300).copy(alpha = 0.15f), RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B).copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "💡 HISTORICAL & NUMISMATIC FACTS",
                        color = Color(0xFFFFB300),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    funFactsList.forEach { fact ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "•",
                                color = Color(0xFFFFB300),
                                fontSize = 16.sp,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Text(
                                text = fact,
                                color = Color.LightGray.copy(alpha = 0.95f),
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // PMD warning box
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color(0xFFFFB300).copy(alpha = 0.2f), RoundedCornerShape(12.dp)),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF334155).copy(alpha = 0.4f))
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "⚠️ NOTE: Post-Mint Damage (PMD) occurs after the coin leaves the factory and holds no numismatic premium. A true factory mint error occurs during blank planchet creation or striking at the mint.",
                    color = Color(0xFFFFB300),
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Folder Name Input field for saving the coin
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B).copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "COLLECTION FOLDER",
                    color = Color(0xFF00E5FF),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    placeholder = { Text("e.g. My Pocket Change Finder", color = Color.Gray) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF00E5FF),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.15f),
                        focusedContainerColor = Color.Black.copy(alpha = 0.2f),
                        unfocusedContainerColor = Color.Black.copy(alpha = 0.2f)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Collection Manager Save & Back Buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Button(
                onClick = onBackToScan,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.1f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(14.dp))
            ) {
                Text("Dismiss Scan", color = Color.White, fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = { onSaveToCollection(folderName) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1.5f)
                    .height(48.dp)
                    .shadow(elevation = 8.dp, shape = RoundedCornerShape(14.dp), clip = false)
            ) {
                Text("Save to Collection", color = Color(0xFF0F172A), fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
fun ComparisonSlider(
    leftBitmap: Bitmap?,
    rightSampleRes: Int,
    modifier: Modifier = Modifier
) {
    var width by remember { mutableStateOf(1) }
    var offsetX by remember { mutableStateOf(0.5f) }

    Box(
        modifier = modifier
            .onGloballyPositioned { coordinates ->
                width = coordinates.size.width
            }
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    offsetX = (offsetX + dragAmount.x / width).coerceIn(0f, 1f)
                }
            }
    ) {
        // Right Image: Certified catalog specimen
        Image(
            painter = painterResource(id = rightSampleRes),
            contentDescription = "Catalog specimen",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )

        // Left Image: Cropped user scan patch
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(offsetX)
                .clip(RoundedCornerShape(0.dp))
        ) {
            if (leftBitmap != null) {
                Image(
                    bitmap = leftBitmap.asImageBitmap(),
                    contentDescription = "User scan",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.DarkGray)
                )
            }
        }

        // Draggable vertical divider bar
        Canvas(modifier = Modifier.fillMaxHeight()) {
            val dragPositionX = width * offsetX
            drawLine(
                color = Color(0xFF00E5FF),
                start = Offset(dragPositionX, 0f),
                end = Offset(dragPositionX, size.height),
                strokeWidth = 4.dp.toPx()
            )
            drawCircle(
                color = Color(0xFF00E5FF),
                radius = 8.dp.toPx(),
                center = Offset(dragPositionX, size.height / 2f)
            )
        }
    }
}
