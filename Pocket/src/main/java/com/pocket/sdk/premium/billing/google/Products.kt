package com.pocket.sdk.premium.billing.google

import java.util.ArrayList

class Products {
    private val monthlySkus = ArrayList<GooglePlayProduct>()
    private val yearlySkus = ArrayList<GooglePlayProduct>()

    var monthly: GooglePlayProduct? = null
        private set

    var yearly: GooglePlayProduct? = null
        private set

    private fun addMonthly(value: GooglePlayProduct) {
        monthlySkus.add(value)
    }

    private fun addYearly(value: GooglePlayProduct) {
        yearlySkus.add(value)
    }

    private fun setCurrentMonthly(value: GooglePlayProduct) {
        monthly = value
    }

    private fun setCurrentYearly(value: GooglePlayProduct) {
        yearly = value
    }

    private val isValid: Boolean
        get() = monthly != null || yearly != null

    fun attachPurchases(purchases: List<Any>) {}

    companion object {
        fun create(skus: ProductList, available: List<GooglePlayProduct>): Products? {
            val products = Products()
            for (product in available) {
                val sku = product.sku
                if (skus.isMonthly(sku)) {
                    products.addMonthly(product)
                    if (skus.isCurrentMonthly(sku)) {
                        products.setCurrentMonthly(product)
                    }
                } else if (skus.isYearly(sku)) {
                    products.addYearly(product)
                    if (skus.isCurrentYearly(sku)) {
                        products.setCurrentYearly(product)
                    }
                }
            }
            return if (products.isValid) products else null
        }
    }
}
