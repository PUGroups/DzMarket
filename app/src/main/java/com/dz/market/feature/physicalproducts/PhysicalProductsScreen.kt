package com.dz.market.feature.physicalproducts

import androidx.compose.runtime.Composable
import com.dz.market.domain.model.ProductKind
import com.dz.market.feature.products.ProductListScreen

@Composable
fun PhysicalProductsScreen(onOpen: (ProductKind, String?) -> Unit) = ProductListScreen(ProductKind.PHYSICAL, onOpen)
