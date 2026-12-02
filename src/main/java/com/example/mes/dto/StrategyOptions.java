package com.example.mes.dto;

import com.example.mes.common.BusinessException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;

/** 参数快照的唯一规范化入口：缺项使用默认值，未知字段和非法值拒绝。 */
public record StrategyOptions(String priorityRule, String dueDateRule, String processingTimeRule,
                              boolean materialReadyRequired, boolean precedenceRequired,
                              boolean equipmentTypeMatchRequired, boolean shiftWindowRequired,
                              boolean resourceNoOverlapRequired) {
    public static StrategyOptions from(Map<String,Object> input) {
        Map<String,Object> m = input == null ? Map.of() : input;
        Set<String> keys = Set.of("priorityRule","dueDateRule","processingTimeRule","materialReadyRequired",
                "precedenceRequired","equipmentTypeMatchRequired","shiftWindowRequired","resourceNoOverlapRequired");
        for (String key : m.keySet()) if (!keys.contains(key)) throw new BusinessException("不支持的策略参数: " + key);
        return new StrategyOptions(rule(m,"priorityRule","DESC",Set.of("ASC","DESC")),
                rule(m,"dueDateRule","EDD_ASC",Set.of("EDD_ASC","DESC")),
                rule(m,"processingTimeRule","SPT_ASC",Set.of("SPT_ASC","DESC")),
                flag(m,"materialReadyRequired"), flag(m,"precedenceRequired"), flag(m,"equipmentTypeMatchRequired"),
                flag(m,"shiftWindowRequired"), flag(m,"resourceNoOverlapRequired"));
    }
    public static StrategyOptions parse(String json, ObjectMapper mapper) {
        if (json == null || json.isBlank()) return from(null);
        try {
            Map<String,Object> m = mapper.readValue(json, new TypeReference<Map<String,Object>>() {});
            if (m == null) throw new BusinessException("策略参数快照必须是 JSON 对象");
            return from(m);
        } catch (BusinessException e) { throw e; }
        catch (Exception e) { throw new BusinessException("策略参数快照格式错误"); }
    }
    private static String rule(Map<String,Object> m,String key,String def,Set<String> values) {
        Object value=m.getOrDefault(key,def);
        if (!(value instanceof String s) || !values.contains(s)) throw new BusinessException("策略参数 " + key + " 不合法");
        return (String)value;
    }
    private static boolean flag(Map<String,Object> m,String key) {
        Object value=m.getOrDefault(key,Boolean.TRUE);
        if (!(value instanceof Boolean)) throw new BusinessException("策略参数 " + key + " 必须为布尔值");
        return (Boolean)value;
    }
    public Map<String,Object> asMap() {
        Map<String,Object> m=new LinkedHashMap<>();
        m.put("priorityRule",priorityRule); m.put("dueDateRule",dueDateRule); m.put("processingTimeRule",processingTimeRule);
        m.put("materialReadyRequired",materialReadyRequired); m.put("precedenceRequired",precedenceRequired);
        m.put("equipmentTypeMatchRequired",equipmentTypeMatchRequired); m.put("shiftWindowRequired",shiftWindowRequired);
        m.put("resourceNoOverlapRequired",resourceNoOverlapRequired); return m;
    }
}
