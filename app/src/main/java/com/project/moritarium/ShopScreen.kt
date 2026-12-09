package com.project.moritarium

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

// Ganti R.drawable.ic_pine di baris ini kapan saja saat ikon asli Cobalt Seed sudah siap
val COBALT_SEED_ICON = R.drawable.ic_pine

@Composable
fun ShopScreen(
    isDarkTheme: Boolean,
    isEnglish: Boolean,
    username: String,
    currentTotalTrees: Int,
    onTreeAdded: (Int) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var storeItem by remember {
        mutableStateOf(
            StoreItemRecord(
                itemId = "COBALT_SEED",
                itemName = "Cobalt Seed",
                description = if (isEnglish) {
                    "Grows a rare Cobalt Blue Tree in your Forest Calendar when you exceed or extend your daily Shield limit."
                } else {
                    "Menumbuhkan Pohon Biru Kobalt langka di Forest Calendar saat kamu melewati atau memperpanjang batas harian Shield."
                },
                priceIdr = 15000.0
            )
        )
    }

    var isTodayAlreadySaved by remember { mutableStateOf(false) }
    var isLoadingStatus by remember { mutableStateOf(true) }
    var showConfirmDialog by remember { mutableStateOf(false) }
    var isProcessingPayment by remember { mutableStateOf(false) }

    val bgColor = if (isDarkTheme) BgDark else BgLight
    val cardColor = if (isDarkTheme) BgDark else BgLight
    val outlineColor = if (isDarkTheme) Color14 else ColorLightGray
    val textDark = if (isDarkTheme) Color.White else ColorDarkGray
    val textGray = if (isDarkTheme) Color(0xFFB0BEC5) else ColorGray
    val todayDateStr = remember { LocalDate.now().toString() }

    // Muat detail item dari Supabase & cek apakah hari ini sudah punya pohon di kalender
    LaunchedEffect(username) {
        isLoadingStatus = true
        try {
            val fetchedItem = SupabaseManager.client.from("store_items")
                .select { filter { eq("item_id", "COBALT_SEED") } }
                .decodeSingleOrNull<StoreItemRecord>()
            if (fetchedItem != null) {
                storeItem = fetchedItem
            }

            val todayTree = SupabaseManager.client.from("forest_calendar_logs")
                .select {
                    filter {
                        eq("username", username)
                        eq("log_date", todayDateStr)
                    }
                }
                .decodeSingleOrNull<ForestCalendarRecord>()

            isTodayAlreadySaved = todayTree != null
        } catch (_: Exception) {
        } finally {
            isLoadingStatus = false
        }
    }

    // Fungsi proses transaksi (siap dihubungkan ke Lemon Squeezy / Paddle Checkout URL nanti)
    fun executeCobaltSeedPurchase() {
        isProcessingPayment = true
        coroutineScope.launch {
            try {
                val txId = UUID.randomUUID().toString()
                val refCode = "SBX-${System.currentTimeMillis()}"

                // 1. Catat transaksi sukses ke store_transactions
                val newTransaction = StoreTransactionRecord(
                    transactionId = txId,
                    username = username,
                    itemId = storeItem.itemId,
                    targetCalendarDate = todayDateStr,
                    paymentGatewayRef = refCode,
                    amountPaid = if (isEnglish) 0.99 else storeItem.priceIdr,
                    paymentStatus = "SUCCESS",
                    paymentProvider = "SANDBOX"
                )
                SupabaseManager.client.from("store_transactions").insert(newTransaction)

                // 2. Otomatis tumbuhkan Pohon Biru Kobalt (ic_pine) hari ini di forest_calendar_logs
                val cobaltTreeLog = ForestCalendarRecord(
                    username = username,
                    logDate = todayDateStr,
                    treeType = "COBALT",
                    drawableResName = "ic_pine",
                    transactionId = txId
                )
                SupabaseManager.client.from("forest_calendar_logs").insert(cobaltTreeLog)

                // 3. Tambah total pohon pengguna (+1) di tabel users
                val updatedTotal = currentTotalTrees + 1
                SupabaseManager.client.from("users").update({
                    set("total_trees", updatedTotal)
                }) {
                    filter { eq("username", username) }
                }

                onTreeAdded(updatedTotal)
                isTodayAlreadySaved = true
                showConfirmDialog = false

                Toast.makeText(
                    context,
                    if (isEnglish) "Cobalt Tree planted in your Forest Calendar!" else "Pohon Biru Kobalt berhasil tumbuh di kalendermu!",
                    Toast.LENGTH_LONG
                ).show()
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    "Transaksi gagal: ${e.localizedMessage}",
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                isProcessingPayment = false
            }
        }
    }

    if (showConfirmDialog) {
        Dialog(onDismissRequest = { if (!isProcessingPayment) showConfirmDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = cardColor),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        painter = painterResource(id = COBALT_SEED_ICON),
                        contentDescription = "Cobalt Seed",
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = if (isEnglish) "Confirm Purchase" else "Konfirmasi Pembelian",
                        color = textDark,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (isEnglish) {
                            "Buy 1x Cobalt Seed (${'$'}0.99) to immediately grow a Cobalt Tree for today ($todayDateStr)?"
                        } else {
                            "Beli 1x Cobalt Seed (Rp 15.000) untuk langsung menumbuhkan Pohon Biru Kobalt hari ini ($todayDateStr)?"
                        },
                        color = textGray,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(24.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showConfirmDialog = false },
                            enabled = !isProcessingPayment,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (isEnglish) "Cancel" else "Batal", color = textDark)
                        }
                        Button(
                            onClick = { executeCobaltSeedPurchase() },
                            enabled = !isProcessingPayment,
                            colors = ButtonDefaults.buttonColors(containerColor = BrandColor),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (isProcessingPayment) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(if (isEnglish) "Pay Now" else "Bayar", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .statusBarsPadding()
            .padding(16.dp)
    ) {
        Text(
            text = "Store",
            color = textDark,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(20.dp))

        // Kartu Produk Utama: Cobalt Seed
        Card(
            colors = CardDefaults.cardColors(containerColor = cardColor),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, outlineColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
        Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(100.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(BrandColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = COBALT_SEED_ICON),
                        contentDescription = storeItem.itemName,
                        modifier = Modifier.size(64.dp)
                    )
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = storeItem.itemName,
                    color = textDark,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = if (isEnglish) {
                        "Grows a rare Cobalt Blue Tree in your Forest Calendar when you exceed or extend your daily Shield limit."
                    } else {
                        storeItem.description ?: ""
                    },
                    color = textGray,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(20.dp))

                Button(
                    onClick = { showConfirmDialog = true },
                    enabled = !isLoadingStatus && !isTodayAlreadySaved,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandColor,
                        disabledContainerColor = ColorGray.copy(alpha = 0.3f)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    when {
                        isLoadingStatus -> {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        }
                        isTodayAlreadySaved -> {
                            Text(
                                text = if (isEnglish) "Today's Tree Already Grown" else "Pohon Hari Ini Sudah Tumbuh",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                        else -> {
                            val priceLabel = if (isEnglish) "${'$'}0.99" else "Rp 15.000"
                            Text(
                                text = if (isEnglish) "Buy Now • $priceLabel" else "Beli Sekarang • $priceLabel",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }
        }
    }
}