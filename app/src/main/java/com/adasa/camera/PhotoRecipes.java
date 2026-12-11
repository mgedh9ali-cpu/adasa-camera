package com.adasa.camera;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import com.adasa.core.ImageProfile;
import org.json.JSONArray;
import org.json.JSONObject;

/** Private bounded non-destructive recipes. Never exported or includes GPS. */
final class PhotoRecipes {
    private PhotoRecipes(){}
    static void remember(Context context,Uri original,Uri edited,ImageProfile profile,int intensity,boolean enhance,int sharp,double hdrRatio){
        if(original==null||edited==null||original.equals(edited))return;
        try{
            SharedPreferences p=context.getSharedPreferences("photoRecipes",Context.MODE_PRIVATE);
            JSONArray old;try{old=new JSONArray(p.getString("records","[]"));}catch(Exception e){old=new JSONArray();}
            JSONObject recipe=new JSONObject().put("original",original.toString()).put("edited",edited.toString())
                .put("profile",profile.name()).put("intensity",intensity).put("enhance",enhance).put("sharpen",sharp).put("hdrRatio",hdrRatio)
                .put("lut","adasa-srgb-17-v3");
            JSONArray records=new JSONArray();
            for(int i=Math.max(0,old.length()-49);i<old.length();i++)records.put(old.get(i));
            records.put(recipe);p.edit().putString("records",records.toString()).apply();
        }catch(Exception ignored){}
    }
}
