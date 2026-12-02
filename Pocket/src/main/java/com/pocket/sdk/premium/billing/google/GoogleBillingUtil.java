package com.pocket.sdk.premium.billing.google;

public abstract class GoogleBillingUtil {

	static final String TYPE = "subs";

	public static final ProductList PREMIUM = new ProductList(TYPE, GoogleBillingUtilStrings.SKU_MONTHLY, GoogleBillingUtilStrings.SKU_YEARLY)
													.addAlternativeSkusMonthly(GoogleBillingUtilStrings.SKU_AD_FREE_MONTHLY)
													.addAlternativeSkusYearly(GoogleBillingUtilStrings.SKU_AD_FREE_YEARLY);

	public static final ProductList AD_FREE = new ProductList(TYPE, GoogleBillingUtilStrings.SKU_AD_FREE_MONTHLY, GoogleBillingUtilStrings.SKU_AD_FREE_YEARLY)
													.addAlternativeSkusMonthly(GoogleBillingUtilStrings.SKU_MONTHLY)
													.addAlternativeSkusYearly(GoogleBillingUtilStrings.SKU_YEARLY);
}
