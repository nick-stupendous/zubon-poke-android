package com.pocket.sdk.premium.billing.google

class LoadInventoryTask internal constructor(
    private val skus: ProductList,
    private val callback: LoadInventoryCallbacks
) {
    fun execute() {
        callback.onInventoryLoadError(0)
    }

    internal interface LoadInventoryCallbacks {
        fun onInventoryLoaded(products: Products?)
        fun onInventoryLoadError(responseCode: Int)
    }
}
