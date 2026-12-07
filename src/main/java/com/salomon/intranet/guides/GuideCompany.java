package com.salomon.intranet.guides;

/** Public issuer information, configured independently on this API container. */
public record GuideCompany(String name,String ruc,String mtc,String address,String phone,String email) {
    private static String env(String key,int limit){
        String value=System.getenv(key);
        if(value==null)return "";
        value=value.strip();
        return value.length()>limit?value.substring(0,limit):value;
    }
    public static GuideCompany current(){
        String name=env("GUIDE_COMPANY_NAME",120);
        String ruc=env("GUIDE_COMPANY_RUC",11);
        if(!ruc.matches("[0-9]{11}"))ruc="";
        return new GuideCompany(name.isBlank()?"SALOMON Group & Asociados SAC":name,ruc,env("GUIDE_COMPANY_MTC",60),
            env("GUIDE_COMPANY_ADDRESS",120),env("GUIDE_COMPANY_PHONE",80),env("GUIDE_COMPANY_EMAIL",100));
    }
}
