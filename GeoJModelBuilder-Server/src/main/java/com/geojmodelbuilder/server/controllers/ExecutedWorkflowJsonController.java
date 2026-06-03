package com.geojmodelbuilder.server.controllers;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import com.geojmodelbuilder.server.ServerResponse;
import com.geojmodelbuilder.server.entities.ExecutedWorkflowInfo;
import com.geojmodelbuilder.server.entities.ExecutedWorkflowInfoRepository;
import com.geojmodelbuilder.server.util.ExecutedWorkflowInfoUtil;

/**
 * @author qiaoyun
 * @since 2025-06
 * ExecutedWorkflowJsonController 针对 WPS 2.0 / OGC API – Processes 的 JSON 模式提供专门接口。
 */
@RestController
@RequestMapping(path = "/workflow/executed/json")
public class ExecutedWorkflowJsonController {

    @Autowired
    private ExecutedWorkflowInfoRepository execrepository;

    /**
     * 通过任务ID (uuid) 获取已执行工作流的 JSON 详情 (jsonText)。
     * 仅针对 version="2.0" 的记录有效，若记录为 version="1.0" 或不存在则报错。
     * <p>
     * 示例：GET /workflow/executed/json/detail?uuid=xxx
     */
    @GetMapping("/detail")
    public Object detail(@RequestParam("uuid") String uuid) {
        ExecutedWorkflowInfo info = execrepository.findWorkflowByTaskId(uuid);
        if (info == null) {
            return new ServerResponse(400, "没有该ID的任务", "");
        }
        if (!"2.0".equals(info.getVersion())) {
            return new ServerResponse(400, "仅支持 WPS 2.0 / JSON 模式", "");
        }
        String jsonPayload = info.getJsonText();
        if (jsonPayload == null || jsonPayload.isEmpty()) {
            return new ServerResponse(400, "JSON 内容为空或未生成", "");
        }
        // 直接返回整个 JSON 文本
        return jsonPayload;
    }

    /**
     * 通过任务ID (uuid) 获取已执行工作流的 JSON 详情 (jsonText)，使用路径变量。
     * <p>
     * 示例：GET /workflow/executed/json/detail/{uuid}
     */
    @GetMapping("/detail/{uuid}")
    public Object detail2(@PathVariable("uuid") String uuid) {
        ExecutedWorkflowInfo info = execrepository.findWorkflowByTaskId(uuid);
        if (info == null) {
            return new ServerResponse(400, "没有该ID的任务", "");
        }
        if (!"2.0".equals(info.getVersion())) {
            return new ServerResponse(400, "仅支持 WPS 2.0 / JSON 模式", "");
        }
        String jsonPayload = info.getJsonText();
        if (jsonPayload == null || jsonPayload.isEmpty()) {
            return new ServerResponse(400, "JSON 内容为空或未生成", "");
        }
        return jsonPayload;
    }

    /**
     * 根据 UUID 获取已执行工作流的概要信息 (不含 JSON 或 XML)，仅针对 version="2.0"。
     * 会将 jsonText 字段保留、xmlText 字段剔除，并返回整个实体对象。
     * <p>
     * 示例：GET /workflow/executed/json/info?uuid=xxx
     */
    @GetMapping("/info")
    public ServerResponse info(@RequestParam("uuid") String uuid) {
        ExecutedWorkflowInfo info = execrepository.findWorkflowByTaskId(uuid);
        if (info == null) {
            return new ServerResponse(400, "没有该ID的任务", "");
        }
        if (!"2.0".equals(info.getVersion())) {
            return new ServerResponse(400, "仅支持 WPS 2.0 / JSON 模式", "");
        }
        // 排除 XML 字段以保证只返回 JSON 相关数据
        ExecutedWorkflowInfoUtil.excludeXML(info);
        return new ServerResponse(200, "成功", info);
    }

    /**
     * 获取所有已执行工作流的信息列表，仅针对 version="2.0" 的记录。
     * 返回所有符合条件的实体，且均已剔除 xmlText。
     * <p>
     * 示例：GET /workflow/executed/json/all
     */
    @GetMapping("/all")
    public ServerResponse all() {
        Iterable<ExecutedWorkflowInfo> allInfos = execrepository.findAll();
        List<ExecutedWorkflowInfo> jsonOnlyList = new ArrayList<>();
        for (ExecutedWorkflowInfo info : allInfos) {
            if ("2.0".equals(info.getVersion())) {
                ExecutedWorkflowInfoUtil.excludeXML(info);
                jsonOnlyList.add(info);
            }
        }
        if (jsonOnlyList.isEmpty()) {
            return new ServerResponse(200, "成功", "当前没有任何 WPS 2.0 / JSON 模式的执行记录");
        }
        return new ServerResponse(200, "成功", jsonOnlyList);
    }

    /**
     * 根据引用 ID 获取所有已执行工作流的信息，仅针对 version="2.0"。
     * 返回所有符合条件的实体列表，且均已剔除 xmlText。
     * <p>
     * 示例：GET /workflow/executed/json/{refid}/all
     */
    @GetMapping("/{refid}/all")
    public ServerResponse refIdAll(@PathVariable("refid") String refid) {
        Iterable<ExecutedWorkflowInfo> infos = execrepository.findWorkflowByRefId(refid);
        if (infos == null) {
            return new ServerResponse(400, "没有该引用ID的任务", "");
        }
        List<ExecutedWorkflowInfo> jsonOnlyList = new ArrayList<>();
        for (ExecutedWorkflowInfo info : infos) {
            if ("2.0".equals(info.getVersion())) {
                ExecutedWorkflowInfoUtil.excludeXML(info);
                jsonOnlyList.add(info);
            }
        }
        if (jsonOnlyList.isEmpty()) {
            return new ServerResponse(200, "成功", "当前没有该引用ID下的 WPS 2.0 / JSON 模式记录");
        }
        return new ServerResponse(200, "成功", jsonOnlyList);
    }
}
