package com.dz.market.feature.digitalproducts

import androidx.compose.runtime.Composable
import com.dz.market.domain.model.ProductKind
import com.dz.market.feature.products.ProductListScreen

@Composable
fun DigitalProductsScreen(onOpen: (ProductKind, String?) -> Unit) = ProductListScreen(ProductKind.DIGITAL, onOpen)
