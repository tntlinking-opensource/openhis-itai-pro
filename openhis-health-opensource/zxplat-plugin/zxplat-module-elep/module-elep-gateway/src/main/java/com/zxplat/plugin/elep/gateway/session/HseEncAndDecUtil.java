/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.gateway.session;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import org.bouncycastle.util.encoders.Hex;

import java.util.Base64;
import java.util.Iterator;
import java.util.Map;



/**
 * 电子凭证加解密和.
 */
public class HseEncAndDecUtil {


    /**
     * sm2签名
     * @param message 未加密报文
     * @param sm4key 渠道sm4密钥
     * @param prvKey 渠道私钥
     * @return 签名串 String
     * @throws Exception
     */
    public static String signature(String message,String sm4key,String prvKey,String appId){
        byte[] messageByte;
        try {
            JSONObject jsonObject = JSON.parseObject(message);
            removeEmpty(jsonObject);
            messageByte = SignUtil.getSignText(jsonObject, sm4key).getBytes("UTF-8");
        }catch (Exception e){
            messageByte = message.getBytes();
        }
        System.out.println("待签名的参数："+ messageByte);
        //byte[] prvKeyBite = Base64.getDecoder().decode(prvKey);
        //byte[] asig = EasyGmUtils.signSm3WithSm2(message.getBytes(StandardCharsets.UTF_8),
                //appId.getBytes(StandardCharsets.UTF_8), prvKeyBite);
        //String signStr = new String(Base64.getEncoder().encode(secKey));
        //return signStr;
        byte[] chnlSecretByte = sm4key.getBytes();
        byte[] prvkey = Base64.getDecoder().decode(prvKey);
        return Base64.getEncoder().encodeToString(EasyGmUtils.signSm3WithSm2(messageByte, chnlSecretByte, prvkey));
    }

    /**
     * sm2验签
     * @param msg sm4解密后报文
     * @param source 原始响应报文
     * @param signData 签名串
     * @param sm4key 渠道密钥
     * @param pubKey 平台公钥
     * @return 验证是否通过 boolean
     * @throws Exception
     */
    public static boolean verify(String msg,String source, String signData,String sm4key,String pubKey){
        byte[] msgByte;
        try {
            JSONObject jsonObject = JSON.parseObject(msg);
            JSONObject jsonObjects = JSON.parseObject(source);
            jsonObjects.remove("signData");
            jsonObjects.remove("encData");
            jsonObjects.put("data",jsonObject);
            removeEmpty(jsonObject);
            String str = SignUtil.getSignText(jsonObjects, sm4key);
            msgByte = str.getBytes("UTF-8");
        }catch (Exception e){
            msgByte = msg.getBytes();
        }
        byte[] signatureByte = Base64.getDecoder().decode(signData),
                chnlSecretByte = sm4key.getBytes(),
                pubKeyByte = Base64.getDecoder().decode(pubKey);

        return EasyGmUtils.verifySm3WithSm2(msgByte, chnlSecretByte, signatureByte, pubKeyByte);
    }


    /**
     * sm4加密
     * @param chnlId 渠道id
     * @param sm4key 渠道sm4密钥
     * @param message 待加密报文
     * @return 加密后的报文内容 String
     * @throws Exception
     */
    public static String sm4Encrypt(String chnlId,String sm4key,String message) throws Exception {
        //用appId加密appSecret获取新秘钥
        byte[] appSecretEncData = EasyGmUtils.sm4Encrypt(chnlId.substring(0, 16).getBytes("UTF-8"), sm4key.getBytes("UTF-8"));
        //新秘钥串
        byte[] secKey = Hex.toHexString(appSecretEncData).toUpperCase().substring(0, 16).getBytes("UTF-8");
        //加密数据
        return Hex.toHexString(EasyGmUtils.sm4Encrypt(secKey, message.getBytes("UTF-8"))).toUpperCase();
    }

    /**
     * sm4解密
     * @param chnlId 渠道id
     * @param sm4key 渠道sm4密钥
     * @param message 待解密报文
     * @return 解密后的报文 String
     * @throws Exception
     */
    public static String sm4Decrypt (String chnlId,String sm4key,String message) throws Exception{
        //生产解密key
        byte[] appSecretEncDataDecode = EasyGmUtils.sm4Encrypt(chnlId.substring(0, 16).getBytes("UTF-8"), sm4key.getBytes("UTF-8"));
        byte[] secKeyDecode = Hex.toHexString(appSecretEncDataDecode).toUpperCase().substring(0, 16).getBytes("UTF-8");
        return new String(EasyGmUtils.sm4Decrypt(secKeyDecode, Hex.decode(message)));
    }

    private final static String version = "1.0.0";
    private final static String encType = "sm4";
    private final static String signType = "sm2";
    /**
     * 创建请求报文
     * @param chnlId 渠道id
     * @param encData 加密的报文
     * @param signData 签名的报文
     * @param transType 请求接口名
     * @return
     */
    public static JSONObject buildMsg(String chnlId,String encData,String signData,String transType){
        JSONObject jsonObject = new JSONObject();
        jsonObject.put("appId",chnlId);
        jsonObject.put("encData",encData);
        jsonObject.put("encType",encType);
        jsonObject.put("signData",signData);
        jsonObject.put("signType",signType);
        jsonObject.put("timestamp", System.currentTimeMillis());
        jsonObject.put("transType",transType);
        jsonObject.put("version",version);
        return jsonObject;
    }

    /**
     * 创建和加密请求报文
     * @param chnlId 渠道id
     * @param sm4key 渠道sm4密钥
     * @param prvkey 渠道私钥
     * @param transType 请求接口名
     * @param body 原始未加密的请求报文体
     * @return
     * @throws Exception
     */
    public static JSONObject encryptMsg(String chnlId,String sm4key,String prvkey,String transType,JSONObject body) throws Exception {
        return encryptMsg(chnlId, sm4key, prvkey, transType, body, encType, signType);
    }

    /**
     * @param encTypeVal 加密类型字面量：吉林 REST 用 {@code sm4}；内蒙古 FSI/联德用 {@code SM4}
     * @param signTypeVal 签名类型字面量：吉林 {@code sm2}；内蒙古 {@code SM2}
     */
    public static JSONObject encryptMsg(
            String chnlId,
            String sm4key,
            String prvkey,
            String transType,
            JSONObject body,
            String encTypeVal,
            String signTypeVal) throws Exception {
        JSONObject jsonObject = new JSONObject();
        jsonObject.put("appId",chnlId);
        jsonObject.put("encType", encTypeVal);
        jsonObject.put("data",body);
        jsonObject.put("signType", signTypeVal);
        jsonObject.put("timestamp", System.currentTimeMillis());
        jsonObject.put("transType",transType);
        jsonObject.put("version",version);
        //加密后的报文
        String encData = sm4Encrypt(chnlId,sm4key, body.toJSONString());
        //签名（须与最终 wire 中 encType/signType 一致，勿事后改大小写）
        String signData = signature(jsonObject.toJSONString(), sm4key, prvkey,chnlId);
        jsonObject.remove("data");
        jsonObject.put("encData",encData);
        jsonObject.put("signData",signData);
        return jsonObject;
    }

    /**
     * 内蒙古联德 FSI：对齐旧 HIS {@code doEncAndSign}，并对 tyjk 入口实测通过签名校验的组合：
     * <ul>
     *   <li>encType/signType = SM4/SM2</li>
     *   <li>timestamp = epoch 毫秒字符串（HIS）；yyyyMMddHHmmss+version 亦可过签</li>
     *   <li>无 transType；默认可无 version</li>
     *   <li>SM2 不 setParameter(appSecret)（否则局端一律签名不一致）</li>
     * </ul>
     */
    public static JSONObject encryptMsgFsi(String chnlId, String sm4key, String prvkey, JSONObject body)
            throws Exception {
        // 与 HIS EncUtil.doEncAndSign / LdEpcTest 对齐：毫秒时间戳字符串、SM4/SM2、无 version/transType
        String appId = chnlId == null ? "" : chnlId.trim();
        String appSecret = sm4key == null ? "" : sm4key.trim();
        String privateKey = prvkey == null ? "" : prvkey.trim();
        String timestamp = String.valueOf(System.currentTimeMillis());
        // 叶子一律转字符串并去空，避免 Integer/空串导致签文与局端 TreeMap 序列化不一致
        JSONObject normalized = normalizeFsiBody(body);
        String plain = normalized.toJSONString();
        String encData = sm4Encrypt(appId, appSecret, plain);

        // 对齐 HIS：先组 RequestDTO 字段，再 put data 后签名（encData 在 ignore 列表中）
        JSONObject signDto = new JSONObject();
        signDto.put("appId", appId);
        signDto.put("timestamp", timestamp);
        signDto.put("encType", "SM4");
        signDto.put("signType", "SM2");
        signDto.put("encData", encData);
        signDto.put("data", JSON.parseObject(plain));

        String signText = SignUtil.getSignText(signDto, appSecret);
        byte[] messageByte = signText.getBytes("UTF-8");
        byte[] prvKeyBytes = Base64.getDecoder().decode(privateKey);
        // hsaf EasyGmUtils 虽接收 userId，但字节码未 setParameter；此处同样走 BC 默认 ID
        String signData = Base64.getEncoder().encodeToString(
                EasyGmUtils.signSm3WithSm2(messageByte, appSecret.getBytes("UTF-8"), prvKeyBytes));

        // 字段顺序对齐 PrescriptionRequestDto：appId/timestamp/encType/encData/signType/signData
        JSONObject wire = new JSONObject();
        wire.put("appId", appId);
        wire.put("timestamp", timestamp);
        wire.put("encType", "SM4");
        wire.put("encData", encData);
        wire.put("signType", "SM2");
        wire.put("signData", signData);
        return wire;
    }

    /**
     * FSI 业务体规范化：嵌套 Map/List 保留结构，叶子 toString+trim，空串丢弃。
     */
    public static JSONObject normalizeFsiBody(JSONObject body) {
        if (body == null) {
            return new JSONObject();
        }
        Object normalized = normalizeFsiNode(body);
        if (normalized instanceof JSONObject jsonObject) {
            return jsonObject;
        }
        return JSON.parseObject(JSON.toJSONString(normalized));
    }

    private static Object normalizeFsiNode(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof JSONObject jsonObject) {
            JSONObject out = new JSONObject();
            for (Map.Entry<String, Object> entry : jsonObject.entrySet()) {
                Object child = normalizeFsiNode(entry.getValue());
                if (child == null) {
                    continue;
                }
                if (child instanceof String str && ElepTextSupport.isEmpty(str)) {
                    continue;
                }
                out.put(entry.getKey(), child);
            }
            return out;
        }
        if (value instanceof JSONArray jsonArray) {
            JSONArray out = new JSONArray();
            for (int i = 0; i < jsonArray.size(); i++) {
                Object child = normalizeFsiNode(jsonArray.get(i));
                if (child == null) {
                    continue;
                }
                if (child instanceof String str && ElepTextSupport.isEmpty(str)) {
                    continue;
                }
                out.add(child);
            }
            return out;
        }
        if (value instanceof Map<?, ?> map) {
            JSONObject asJson = new JSONObject();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                asJson.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return normalizeFsiNode(asJson);
        }
        if (value instanceof Iterable<?> iterable && !(value instanceof CharSequence)) {
            JSONArray asArr = new JSONArray();
            for (Object item : iterable) {
                asArr.add(item);
            }
            return normalizeFsiNode(asArr);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 解密报文
     * @param jsonObject 医保电子凭证响应的原始加密报文
     * @param sm4key 渠道sm4密钥
     * @param pubKey 平台公钥
     * @param chnlIdSrc 渠道id（兼容旧中台报文返回参数无渠道id参数情况）
     * @return
     * @throws Exception
     */
    public static String decryptMsg(JSONObject jsonObject,String sm4key,String pubKey,String chnlIdSrc) throws Exception {
        String chnlId = (String) jsonObject.get("appId");
        chnlId = ElepTextSupport.isEmpty(chnlId)?chnlIdSrc:chnlId;
        String msg = (String) jsonObject.get("encData");
        String message = (String) jsonObject.get("message");
        String code = (String) jsonObject.get("code");
        if (!"0".equals(code)){
            throw new RuntimeException(message);
        }
        //解密
        String msgS = sm4Decrypt(chnlId,sm4key,msg);
        //验签
        String signData = (String) jsonObject.get("signData");
        boolean flag = verify(msgS,jsonObject.toJSONString(),signData,sm4key,pubKey);
        if (!flag){
            throw new RuntimeException("验签失败！！！");
        }
        return msgS;
    }

    /**
     * 移除json中空值的键值对
     * @param jsonObject
     */
    private static void removeEmpty(JSONObject jsonObject){
        Iterator<Map.Entry<String, Object>> it = jsonObject.entrySet().iterator();
        while (it.hasNext()){
            Map.Entry<String, Object> entry = it.next();
            Object value = entry.getValue();
            if (value instanceof JSONArray) {
                JSONArray jsonArray = (JSONArray) value;
                // 数组长度为0时将其处理,防止Gson转换异常
                if (jsonArray.size() == 0) {
                    it.remove();
                } else {
                    for (Object o : jsonArray) {
                        JSONObject asJsonObject = (JSONObject) o;
                        removeEmpty(asJsonObject);
                    }
                }
            }
            if (value instanceof JSONObject) {
                JSONObject asJsonObject = (JSONObject) value;
                removeEmpty(asJsonObject);
            }
            if (value == null){
                it.remove();
            }
            if (value instanceof String &&ElepTextSupport.isEmpty(value)){
                it.remove();
            }
        }
    }

    public static void main(String[] args) throws Exception{

        /**
         * 生成sm2公私钥
         */
//        System.out.println(SM2Util.getKeyPairStr());


        /**
         * 渠道id
         */
        String chnlId = "";
        /**
         * 渠道私钥
         */
        String prvkey = "TcuVE2p/=";
        /**
         * 渠道密钥
         */
        String sm4key = "";
        /**
         * 平台公钥
         */
        String pubKey = "+++Vvnrxdp8CnkYFXBdu6c=";

        /**
         * 报文体
         */
        JSONObject body = new JSONObject();
        body.put("appUserId","ohNH9sgKsmJC3tR_spm9jcQx_bh");
        body.put("appId",chnlId);
        body.put("idNo","");
        body.put("idType","01");
        body.put("userName","");
        body.put("authCode","111111");
        body.put("redirectURL","www.baidu.com");
        body.put("phone","18050860136");
        body.put("certificateStatus","asdas");


        JSONObject s1 = encryptMsg(chnlId,sm4key,prvkey,"ec.gen.link",body);
        System.out.println("加密后的报文:"+s1);

        String s2 = decryptMsg(s1,sm4key,pubKey,chnlId);
        System.out.println("解密后的报文:"+s2);

    }

}
