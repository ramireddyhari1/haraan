package com.haraan.app.ui.main

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Backpack
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SportsBaseball
import androidx.compose.material.icons.outlined.SportsBasketball
import androidx.compose.material.icons.outlined.SportsCricket
import androidx.compose.material.icons.outlined.SportsFootball
import androidx.compose.material.icons.outlined.SportsKabaddi
import androidx.compose.material.icons.outlined.SportsTennis
import androidx.compose.material.icons.outlined.SportsVolleyball
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haraan.app.data.ApiConfig
import com.haraan.app.ui.components.AutoRefresh
import com.haraan.app.ui.theme.HaraanColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * The Store lane — sports gear that opens on Amazon. Black & white theme (black header band,
 * greys, black actions); only "Out of stock" keeps its red.
 *
 * Products come from /control → App Content → Store Products via GET /api/store/products;
 * the server adds Haraan's Amazon Associates tag to every Buy link. No prices are shown:
 * Amazon's Associates rules forbid prices that don't come live from its Product API, so a
 * card says "See price on Amazon" and Buy opens the product there (the Amazon app when
 * installed). Category circles and sport tiles filter the product grid. The disclosure
 * line Amazon requires sits at the bottom.
 */
@Composable
internal fun StoreTabScreen(
  searchQuery: String,
  onListShopClick: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val listState = rememberLazyListState()

  var products by remember { mutableStateOf<List<StoreItem>?>(null) }
  var disclosure by remember { mutableStateOf(DEFAULT_DISCLOSURE) }
  // One filter at a time: a category key ("bats") or a sport key ("cricket"); null = all.
  var category by rememberSaveable { mutableStateOf<String?>(null) }
  var sport by rememberSaveable { mutableStateOf<String?>(null) }

  AutoRefresh(intervalMs = 60_000L) {
    withContext(Dispatchers.IO) {
      runCatching {
        val conn = (java.net.URL("${ApiConfig.BASE_URL}/api/store/products").openConnection()
          as java.net.HttpURLConnection).apply { connectTimeout = 8000; readTimeout = 8000 }
        val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        val arr = root.optJSONArray("products")
        val list = (0 until (arr?.length() ?: 0)).mapNotNull { i ->
          val o = arr!!.getJSONObject(i)
          val buy = o.optString("buyUrl")
          if (buy.isBlank()) null else StoreItem(
            id = o.optInt("id"),
            title = o.optString("title"),
            brand = o.optString("brand").takeIf { it.isNotBlank() && it != "null" },
            image = o.optString("image"),
            category = o.optString("category"),
            sport = o.optString("sport"),
            badge = o.optString("badge").takeIf { it.isNotBlank() && it != "null" },
            buyUrl = buy,
            price = if (o.isNull("price")) null else o.optDouble("price").takeIf { !it.isNaN() },
            mrp = if (o.isNull("mrp")) null else o.optDouble("mrp").takeIf { !it.isNaN() },
            savingsPct = if (o.isNull("savingsPct")) null else o.optInt("savingsPct"),
            availability = if (o.isNull("availability")) null else o.optString("availability"),
            priceCheckedAt = if (o.isNull("priceCheckedAt")) null else o.optString("priceCheckedAt"),
          )
        }
        list to root.optString("disclosure").ifBlank { DEFAULT_DISCLOSURE }
      }.onSuccess { (list, d) ->
        // Keep what we have on a failed fetch; replace only on success.
        if (list != products) products = list
        disclosure = d
      }.onFailure { if (products == null) products = emptyList() }
    }
  }

  val openBuy: (StoreItem) -> Unit = { p ->
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(p.buyUrl))) }
  }
  // Real product photos for the circles and sport tiles: the first live product in each
  // category / sport (as ordered in /control). Icons stay only as the fallback.
  val categoryPhoto = remember(products) {
    products.orEmpty().groupBy { it.category }.mapValues { it.value.first().image }
  }
  val sportPhoto = remember(products) {
    products.orEmpty().filter { it.sport != "any" }.groupBy { it.sport }.mapValues { it.value.first().image }
  }
  val query = searchQuery.trim()
  val shown = products.orEmpty().filter { p ->
    (category == null || p.category == category) &&
      (sport == null || p.sport == sport || p.sport == "any") &&
      (query.isEmpty() || p.title.contains(query, true) || (p.brand?.contains(query, true) == true))
  }
  val filterLabel = when {
    category != null -> StoreCategories.firstOrNull { it.key == category }?.title
    sport != null -> StoreSports.firstOrNull { it.key == sport }?.title?.plus(" gear")
    else -> null
  }
  // Index of the products header in the list below, for "jump to products" on a filter tap.
  val productsHeaderIndex = if (query.isEmpty()) 3 else 0
  val pickCategory: (String?) -> Unit = { key ->
    category = key; sport = null
    scope.launch { listState.animateScrollToItem(productsHeaderIndex) }
  }
  val pickSport: (String?) -> Unit = { key ->
    sport = key; category = null
    scope.launch { listState.animateScrollToItem(productsHeaderIndex) }
  }

  LazyColumn(
    state = listState,
    modifier = Modifier
      .fillMaxSize()
      .background(HaraanColors.Background),
    contentPadding = PaddingValues(top = 14.dp, bottom = 120.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    if (query.isEmpty()) {
      // 0. Category circles — the shopping-app top strip.
      item {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          items(StoreCategories) { c ->
            StoreCategoryCircle(c, image = categoryPhoto[c.key], selected = category == c.key, onClick = {
              pickCategory(if (category == c.key) null else c.key)
            })
          }
        }
      }
      // 1. Promo banners.
      item {
        StorePromoCarousel(onAction = { promo ->
          when {
            promo.sell -> onListShopClick()
            promo.sport != null -> pickSport(promo.sport)
            else -> pickCategory(null)
          }
        })
      }
      // 2. Shop by sport.
      item {
        Column {
          StoreSectionTitle("Shop by sport", "Kit for the game you play")
          Spacer(Modifier.height(12.dp))
          StoreSportGrid(selected = sport, photos = sportPhoto, onClick = { s -> pickSport(if (sport == s.key) null else s.key) })
        }
      }
    }

    // 3. Products.
    item(key = "products-header") {
      Row(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(Modifier.weight(1f)) {
          Text(
            when {
              query.isNotEmpty() -> "Results for “$query”"
              filterLabel != null -> filterLabel
              else -> "Top picks"
            },
            color = HaraanColors.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold,
          )
          Spacer(Modifier.height(2.dp))
          Text(
            if (products == null) "Loading products…"
            else "${shown.size} ${if (shown.size == 1) "product" else "products"} · " +
              (if (shown.any { it.price != null }) "Live Amazon prices" else "Buy on Amazon"),
            color = HaraanColors.TextSecondary, fontSize = 13.sp,
          )
        }
        if (filterLabel != null) {
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(50))
              .background(Color.White)
              .border(1.dp, Color(0xFFE4E4E7), RoundedCornerShape(50))
              .clickable { category = null; sport = null }
              .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Clear", color = HaraanColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Outlined.Close, contentDescription = null, tint = HaraanColors.TextSecondary, modifier = Modifier.size(14.dp))
          }
        }
      }
    }

    when {
      products == null -> item { StoreProductSkeleton() }
      shown.isEmpty() -> item {
        Text(
          if (products!!.isEmpty()) "Products are on their way. Check back soon."
          else "Nothing here yet. Try another category or sport.",
          color = HaraanColors.TextSecondary,
          fontSize = 14.sp,
          modifier = Modifier.padding(horizontal = 16.dp),
        )
      }
      else -> shown.chunked(2).forEach { pair ->
        item(key = "store-p-" + pair.joinToString("-") { it.id.toString() }) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            pair.forEach { p -> StoreProductCard(p, onBuy = { openBuy(p) }, modifier = Modifier.weight(1f)) }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
          }
        }
      }
    }

    // 4. Seller banner.
    if (query.isEmpty()) item { StoreSellerBanner(onListShopClick, Modifier.padding(horizontal = 16.dp)) }

    // 5. Amazon's required disclosure.
    item {
      Text(
        disclosure,
        color = HaraanColors.TextSecondary.copy(alpha = 0.85f),
        fontSize = 11.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 24.dp),
      )
    }
  }
}

private const val DEFAULT_DISCLOSURE = "As an Amazon Associate, Haraan earns from qualifying purchases."

// ── Data ────────────────────────────────────────────────────────────────────────────────

private data class StoreItem(
  val id: Int,
  val title: String,
  val brand: String?,
  val image: String,
  val category: String,
  val sport: String,
  val badge: String?,
  val buyUrl: String,
  // Live Amazon price (server sends these only while under 24 h old); null = no price.
  val price: Double? = null,
  val mrp: Double? = null,
  val savingsPct: Int? = null,
  val availability: String? = null,
  val priceCheckedAt: String? = null,
)

private data class StoreCategory(val key: String, val title: String, val icon: ImageVector, val tint: Color, val wash: Color)

private data class StoreSport(val key: String, val title: String, val icon: ImageVector, val tint: Color, val wash: Color)

// Keys match StoreProduct::CATEGORIES on the server.
private val StoreCategories = listOf(
  StoreCategory("bats", "Bats", Icons.Outlined.SportsCricket, Color(0xFF18181B), Color(0xFFF4F4F5)),
  StoreCategory("balls", "Balls", Icons.Outlined.SportsBaseball, Color(0xFF18181B), Color(0xFFF4F4F5)),
  StoreCategory("shoes", "Shoes", Icons.AutoMirrored.Outlined.DirectionsRun, Color(0xFF27272A), Color(0xFFF4F4F5)),
  StoreCategory("jerseys", "Jerseys", Icons.Outlined.Checkroom, Color(0xFF18181B), Color(0xFFF4F4F5)),
  StoreCategory("protection", "Protection", Icons.Outlined.Shield, Color(0xFF18181B), Color(0xFFF4F4F5)),
  StoreCategory("rackets", "Rackets", Icons.Outlined.SportsTennis, Color(0xFF18181B), Color(0xFFF4F4F5)),
  StoreCategory("training", "Training", Icons.Outlined.FitnessCenter, Color(0xFF18181B), Color(0xFFF4F4F5)),
  StoreCategory("bags", "Bags", Icons.Outlined.Backpack, Color(0xFF18181B), Color(0xFFF4F4F5)),
)

// Keys match StoreProduct::SPORTS on the server.
private val StoreSports = listOf(
  StoreSport("cricket", "Cricket", Icons.Outlined.SportsCricket, Color(0xFF18181B), Color(0xFFF4F4F5)),
  StoreSport("football", "Football", Icons.Outlined.SportsFootball, Color(0xFF27272A), Color(0xFFF4F4F5)),
  StoreSport("badminton", "Badminton", Icons.Outlined.SportsTennis, Color(0xFF18181B), Color(0xFFF4F4F5)),
  StoreSport("basketball", "Basketball", Icons.Outlined.SportsBasketball, Color(0xFF18181B), Color(0xFFF4F4F5)),
  StoreSport("volleyball", "Volleyball", Icons.Outlined.SportsVolleyball, Color(0xFF18181B), Color(0xFFF4F4F5)),
  StoreSport("table_tennis", "Table tennis", Icons.Outlined.SportsTennis, Color(0xFF18181B), Color(0xFFF4F4F5)),
  StoreSport("kabaddi", "Kabaddi", Icons.Outlined.SportsKabaddi, Color(0xFF18181B), Color(0xFFF4F4F5)),
  StoreSport("fitness", "Fitness", Icons.Outlined.FitnessCenter, Color(0xFF18181B), Color(0xFFF4F4F5)),
)

private data class StorePromo(
  val kicker: String,
  val title: String,
  val body: String,
  val cta: String,
  val bg: Color,
  val accent: Color,
  val art: ImageVector,
  val sport: String? = null,
  val sell: Boolean = false,
)

private val StorePromos = listOf(
  StorePromo(
    "CRICKET", "Cricket season,\nsorted.", "Bats, balls, pads and helmets from SG and SS.",
    "Shop cricket", Color(0xFF0A0A0A), Color(0xFFFFFFFF), Icons.Outlined.SportsCricket, sport = "cricket",
  ),
  StorePromo(
    "BADMINTON", "Rackets and\nshuttles.", "Yonex rackets, Mavis shuttles and kit bags.",
    "Shop badminton", Color(0xFF18181B), Color(0xFFD4D4D8), Icons.Outlined.SportsTennis, sport = "badminton",
  ),
  StorePromo(
    "FOR SHOP OWNERS", "Sell your gear\non Haraan.", "Reach the players who book grounds near your shop.",
    "Talk to us", Color(0xFF27272A), Color(0xFFD4D4D8), Icons.Outlined.Storefront, sell = true,
  ),
)

// ── Pieces ──────────────────────────────────────────────────────────────────────────────

@Composable
private fun StoreSectionTitle(title: String, subtitle: String) {
  Column(Modifier.padding(horizontal = 16.dp)) {
    Text(title, color = HaraanColors.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(2.dp))
    Text(subtitle, color = HaraanColors.TextSecondary, fontSize = 13.sp)
  }
}

@Composable
private fun StoreCategoryCircle(c: StoreCategory, image: String?, selected: Boolean, onClick: () -> Unit) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .width(68.dp)
      .clickable(onClick = onClick),
  ) {
    Box(
      modifier = Modifier
        .size(64.dp)
        .clip(CircleShape)
        .background(if (image != null) Color.White else c.wash)
        .border(if (selected) 2.5.dp else 1.dp, if (selected) c.tint else Color(0xFFE4E4E7), CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      if (image != null) {
        // The product photo itself, shot on white — what a shopping app's top strip shows.
        AsyncImage(
          model = image,
          contentDescription = null,
          contentScale = ContentScale.Fit,
          modifier = Modifier.fillMaxSize().padding(9.dp),
        )
      } else {
        Icon(c.icon, contentDescription = null, tint = c.tint, modifier = Modifier.size(28.dp))
      }
    }
    Spacer(Modifier.height(6.dp))
    Text(
      c.title,
      color = if (selected) c.tint else HaraanColors.TextPrimary,
      fontSize = 12.sp,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      maxLines = 1,
      textAlign = TextAlign.Center,
    )
  }
}

@Composable
private fun StorePromoCarousel(onAction: (StorePromo) -> Unit) {
  val pager = rememberPagerState(pageCount = { StorePromos.size })
  // Gentle auto-advance; restarts whenever the user swipes.
  LaunchedEffect(pager.currentPage) {
    delay(4500)
    pager.animateScrollToPage((pager.currentPage + 1) % StorePromos.size)
  }
  Column {
    HorizontalPager(
      state = pager,
      contentPadding = PaddingValues(horizontal = 16.dp),
      pageSpacing = 12.dp,
    ) { page ->
      val p = StorePromos[page]
      StorePromoBanner(p, onClick = { onAction(p) })
    }
    Spacer(Modifier.height(10.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
      StorePromos.indices.forEach { i ->
        val on = pager.currentPage == i
        val w by animateDpAsState(if (on) 18.dp else 6.dp, label = "promoDot")
        val col by animateColorAsState(if (on) Color(0xFF0A0A0A) else Color(0xFFD4D4D8), label = "promoDotColor")
        Box(
          Modifier
            .padding(horizontal = 3.dp)
            .height(6.dp)
            .width(w)
            .clip(RoundedCornerShape(50))
            .background(col)
        )
      }
    }
  }
}

@Composable
private fun StorePromoBanner(p: StorePromo, onClick: () -> Unit) {
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .aspectRatio(1.9f)
      .clip(RoundedCornerShape(22.dp))
      .background(p.bg)
      .clickable(onClick = onClick),
  ) {
    // One oversized sport glyph, cropped off the right edge — the banner's only artwork.
    Icon(
      p.art,
      contentDescription = null,
      tint = Color.White.copy(alpha = 0.10f),
      modifier = Modifier
        .align(Alignment.CenterEnd)
        .offset(x = 46.dp)
        .size(210.dp)
        .rotate(-14f),
    )
    Column(
      modifier = Modifier
        .align(Alignment.CenterStart)
        .padding(start = 22.dp, end = 110.dp),
    ) {
      Text(p.kicker, color = p.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
      Spacer(Modifier.height(6.dp))
      Text(p.title, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 26.sp)
      Spacer(Modifier.height(6.dp))
      Text(p.body, color = Color.White.copy(alpha = 0.82f), fontSize = 12.sp, lineHeight = 16.sp, maxLines = 2)
      Spacer(Modifier.height(12.dp))
      Row(
        modifier = Modifier
          .clip(RoundedCornerShape(50))
          .background(Color.White)
          .padding(start = 14.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(p.cta, color = p.bg, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = p.bg, modifier = Modifier.size(14.dp))
      }
    }
  }
}

@Composable
private fun StoreSportGrid(selected: String?, photos: Map<String, String>, onClick: (StoreSport) -> Unit) {
  Column(
    modifier = Modifier.padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    StoreSports.chunked(4).forEach { row ->
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        row.forEach { s ->
          val on = selected == s.key
          val photo = photos[s.key]
          Column(
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(16.dp))
              .background(s.wash)
              .border(if (on) 2.dp else 0.dp, if (on) s.tint else Color.Transparent, RoundedCornerShape(16.dp))
              .clickable { onClick(s) }
              .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            // A real product photo for the sport on a white card; the icon only as a fallback.
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White),
              contentAlignment = Alignment.Center,
            ) {
              if (photo != null) {
                AsyncImage(
                  model = photo,
                  contentDescription = null,
                  contentScale = ContentScale.Fit,
                  modifier = Modifier.fillMaxSize().padding(8.dp),
                )
              } else {
                Icon(s.icon, contentDescription = null, tint = s.tint, modifier = Modifier.size(26.dp))
              }
            }
            Spacer(Modifier.height(8.dp))
            Text(
              s.title,
              color = HaraanColors.TextPrimary,
              fontSize = 12.sp,
              fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun StoreProductCard(p: StoreItem, onBuy: () -> Unit, modifier: Modifier = Modifier) {
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(18.dp))
      .background(Color.White)
      .border(1.dp, Color(0xFFE4E4E7), RoundedCornerShape(18.dp))
      .clickable(onClick = onBuy),
  ) {
    // Product photo on white, uncropped — shop photos are shot on white.
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(1f)
        .background(Color.White)
        .padding(12.dp),
      contentAlignment = Alignment.Center,
    ) {
      AsyncImage(
        model = p.image,
        contentDescription = p.title,
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize(),
      )
      if (p.badge != null) {
        Text(
          p.badge,
          color = Color.White,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier
            .align(Alignment.TopStart)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF0A0A0A))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        )
      }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFF4F4F5)))
    Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp)) {
      if (p.brand != null) {
        Text(
          p.brand.uppercase(),
          color = HaraanColors.TextSecondary,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 0.8.sp,
          maxLines = 1,
        )
        Spacer(Modifier.height(3.dp))
      }
      Text(
        p.title,
        color = HaraanColors.TextPrimary,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 17.sp,
        maxLines = 2,
        minLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(Modifier.height(4.dp))
      StorePriceBlock(p)
      Spacer(Modifier.height(10.dp))
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(Color(0xFF0A0A0A))
          .clickable(onClick = onBuy)
          .padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Buy on Amazon", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(5.dp))
        Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
      }
    }
  }
}

/**
 * Price as Amazon reported it in the last 24 h — "₹499  ₹799  38% off" plus the check time
 * Amazon requires — or "Out of stock", or the plain "See price on Amazon" when there is none.
 */
@Composable
private fun StorePriceBlock(p: StoreItem) {
  val out = p.availability == "OUT_OF_STOCK" || p.availability == "UNAVAILABLE"
  when {
    out -> Text("Out of stock", color = Color(0xFFB91C1C), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    p.price != null -> Column {
      Row(verticalAlignment = Alignment.Bottom) {
        Text(rupees(p.price), color = HaraanColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        if (p.mrp != null && p.mrp > p.price) {
          Spacer(Modifier.width(6.dp))
          Text(
            rupees(p.mrp),
            color = HaraanColors.TextSecondary,
            fontSize = 11.sp,
            textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough,
            modifier = Modifier.padding(bottom = 2.dp),
          )
        }
        if ((p.savingsPct ?: 0) > 0) {
          Spacer(Modifier.width(6.dp))
          Text(
            "${p.savingsPct}% off",
            color = Color(0xFF27272A),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 2.dp),
          )
        }
      }
      priceTime(p.priceCheckedAt)?.let {
        Text("Amazon price as of $it", color = HaraanColors.TextSecondary, fontSize = 9.5.sp, maxLines = 1)
      }
    }
    else -> Text("See price on Amazon", color = Color(0xFF27272A), fontSize = 11.sp, fontWeight = FontWeight.Medium)
  }
}

private fun rupees(v: Double): String =
  "\u20B9" + java.text.NumberFormat.getIntegerInstance(java.util.Locale("en", "IN")).format(kotlin.math.round(v).toLong())

/** "3:05 PM" today, else "2 Dec, 3:05 PM", in the phone's time zone. */
private fun priceTime(iso: String?): String? = runCatching {
  val t = java.time.OffsetDateTime.parse(iso).atZoneSameInstant(java.time.ZoneId.systemDefault())
  val today = t.toLocalDate() == java.time.LocalDate.now()
  t.format(java.time.format.DateTimeFormatter.ofPattern(if (today) "h:mm a" else "d MMM, h:mm a", java.util.Locale.ENGLISH))
}.getOrNull()

@Composable
private fun StoreProductSkeleton() {
  Row(
    modifier = Modifier.padding(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    repeat(2) {
      Box(
        Modifier
          .weight(1f)
          .height(260.dp)
          .clip(RoundedCornerShape(18.dp))
          .background(Color(0xFFEEEEF0))
      )
    }
  }
}

@Composable
private fun StoreSellerBanner(onClick: () -> Unit, modifier: Modifier = Modifier) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(20.dp))
      .background(Color(0xFF0A0A0A))
      .clickable(onClick = onClick)
      .padding(18.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .size(46.dp)
        .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(Icons.Outlined.Storefront, contentDescription = null, tint = Color(0xFFFFFFFF), modifier = Modifier.size(24.dp))
    }
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) {
      Text("Own a sports shop?", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
      Spacer(Modifier.height(3.dp))
      Text(
        "List it on the Haraan Store. Tell us what you sell and where you are.",
        color = Color.White.copy(alpha = 0.72f),
        fontSize = 12.sp,
        lineHeight = 17.sp,
      )
    }
    Spacer(Modifier.width(10.dp))
    Box(
      modifier = Modifier
        .size(38.dp)
        .background(Color(0xFFFFFFFF), CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = "Talk to us", tint = Color(0xFF0A0A0A), modifier = Modifier.size(18.dp))
    }
  }
}
