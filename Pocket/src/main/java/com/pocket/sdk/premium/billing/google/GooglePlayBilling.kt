package com.pocket.sdk.premium.billing.google

import android.app.Activity
import android.os.Bundle
import com.pocket.sdk.premium.billing.PremiumBillingCallbacks
import com.pocket.sdk.premium.billing.PremiumBillingError
import com.pocket.sdk.premium.billing.PremiumProduct

class GooglePlayBilling(
    private val skus: ProductList,
    private val activity: Activity,
    private val callbacks: PremiumBillingCallbacks,
    savedInstanceState: Bundle?
) {
    enum class SendType {
        NEW_PURCHASE, RESTORE
    }

    fun onSaveInstanceState(outState: Bundle) {}
    fun disconnect() {}

    fun getProductsAsync() {
        callbacks.onProductsLoadError(PremiumBillingError(PremiumBillingError.Type.FATAL, null))
    }

    fun startPurchase(product: PremiumProduct) {
        callbacks.onProductPurchaseFailed(PremiumBillingError(PremiumBillingError.Type.FATAL, null))
    }

    fun activatePurchase(product: GooglePlayProduct, purchaseData: String?, type: SendType) {}
}
