package com.pocket.sdk.premium.billing.google;

import android.os.Parcel;
import android.os.Parcelable;
import androidx.annotation.NonNull;
import com.pocket.sdk.premium.billing.PremiumProduct;

public class GooglePlayProduct extends PremiumProduct implements Parcelable {

    private String purchaseData;

    public GooglePlayProduct() {
        super("$0.00", "FOSS Local Edition", "All features unlocked locally");
    }

    public void setPurchased(String purchaseData) {
        this.purchaseData = purchaseData;
    }

    public boolean isPurchased() {
        return true;
    }

    public String getPurchaseData() {
        return purchaseData;
    }

    public String getSku() { return "foss_local"; }
    public String getType() { return "subs"; }
    public String getPriceMicros() { return "0"; }
    public String getPriceCurrencyCode() { return "USD"; }

    @Override
    public @NonNull String toString() {
        return "GooglePlayProduct(foss_local)";
    }

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel out, int flags) {
        out.writeString(purchaseData);
    }

    public static final Parcelable.Creator<GooglePlayProduct> CREATOR = new Parcelable.Creator<GooglePlayProduct>() {
        @Override
        public GooglePlayProduct createFromParcel(Parcel in) {
            GooglePlayProduct product = new GooglePlayProduct();
            product.setPurchased(in.readString());
            return product;
        }

        @Override
        public GooglePlayProduct[] newArray(int size) {
            return new GooglePlayProduct[size];
        }
    };
}
