package com.geojmodelbuilder.core.resource.ogc.wps2;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

/**
 * WPS2Service 支持 OGC API - Processes (WPS 2.0) 的服务抽象。
 * 通过 HTTP+JSON 与服务端 /processes 端点交互，获取可用流程并封装为 WPS2Process 对象。
 */
public class WPS2Service {
    private final String baseUrl;
    private final HttpClient http;
    private final ObjectMapper mapper;
    private final List<WPS2Process> processes = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();

    // ===== 服务级别元数据（从 landing page 解析） =====
    private String providerName;
    private String serviceDescription;
    private boolean supportAsync;
    private boolean supportSync;
    private List<String> supportedFormats = new ArrayList<>();
    private boolean landingParsed;

    /**
     * 构造 WPS2Service
     *
     * @param baseUrl 服务根 URL，需要包含协议和主机
     */
    public WPS2Service(String baseUrl) {
        this(baseUrl, HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build());
    }

    /**
     * 使用共享 HttpClient 构造 WPS2Service（推荐，减少连接开销）。
     *
     * @param baseUrl    服务根 URL
     * @param sharedHttp 共享的 HttpClient 实例
     */
    public WPS2Service(String baseUrl, HttpClient sharedHttp) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl : baseUrl + "/";
        this.http = sharedHttp;
        this.mapper = new ObjectMapper();
    }

    /**
     * 默认分页大小（依据 OGC API 规范，服务端默认 limit 通常为 10~100）
     */
    private static final int DEFAULT_PAGE_LIMIT = 50;

    /**
     * 最大分页数量，防止无限循环
     */
    private static final int MAX_PAGES = 20;

    /**
     * 解析服务，获取 /processes 列表并初始化 WPS2Process 实例。
     * 支持 OGC API - Processes 分页（通过 links[rel=next] 遍历多页）。
     *
     * @return true 成功，false 失败
     */
    public boolean parseService() {
        processes.clear();
        errors.clear();

        String url = baseUrl + "processes?limit=" + DEFAULT_PAGE_LIMIT;
        int pageCount = 0;

        try {
            while (url != null && pageCount < MAX_PAGES) {
                pageCount++;
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .header("Accept", "application/json")
                        .GET().build();
                HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());

                if (resp.statusCode() != 200) {
                    errors.add("Failed to fetch processes: HTTP " + resp.statusCode());
                    return false;
                }

                JsonNode root = mapper.readTree(resp.body());
                JsonNode procArray = root.path("processes");

                if (!procArray.isArray()) {
                    errors.add("'processes' field is not an array");
                    return false;
                }

                for (JsonNode node : procArray) {
                    String id = node.path("id").asText();
                    if (id == null || id.isEmpty()) {
                        continue;
                    }
                    String title = node.path("title").asText(id);
                    WPS2Process proc = new WPS2Process(baseUrl, id, this.http);
                    proc.loadDescription();
                    if (proc.getJsonDescription() == null) {
                        // 描述加载失败：记录错误，跳过此流程
                        errors.add("Failed to load description for process: " + id
                                + " — " + String.join("; ", proc.getErrors()));
                        continue;
                    }
                    proc.setTitle(title);
                    processes.add(proc);
                }

                // 检查是否有下一页
                url = findNextLink(root);
            }

            if (pageCount >= MAX_PAGES) {
                errors.add("Reached max pages (" + MAX_PAGES + "), results may be truncated");
            }

            return true;
        } catch (IOException e) {
            errors.add("Exception parsing service: " + e.getMessage());
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            errors.add("Service parsing interrupted: " + e.getMessage());
            return false;
        }
    }

    /**
     * 从 OGC API 响应中查找 links[rel=next] 的下一页 URL
     */
    private String findNextLink(JsonNode root) {
        JsonNode links = root.path("links");
        if (!links.isArray()) {
            return null;
        }
        for (JsonNode link : links) {
            String rel = link.path("rel").asText("");
            if ("next".equalsIgnoreCase(rel)) {
                String href = link.path("href").asText(null);
                if (href != null && !href.isEmpty()) {
                    return href;
                }
            }
        }
        return null;
    }

    /**
     * 获取所有 WPS2Process
     */
    public List<WPS2Process> getProcesses() {
        return processes;
    }

    /**
     * 根据 processId 查找对应流程对象
     */
    public WPS2Process getProcessById(String processId) {
        return processes.stream()
                .filter(p -> p.getProcessId().equals(processId))
                .findFirst().orElse(null);
    }

    /**
     * 获取错误列表
     */
    public List<String> getErrors() {
        return errors;
    }

    /**
     * 解析 landing page（baseUrl），提取服务级别的元数据。
     * 包括：服务描述、提供者名称、支持的作业控制模式、支持的响应格式等。
     */
    public void parseLandingPage() {
        if (landingParsed) return;
        landingParsed = true;
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl))
                    .header("Accept", "application/json")
                    .GET().build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                return;
            }
            JsonNode root = mapper.readTree(resp.body());

            // 服务描述
            String desc = root.path("description").asText(null);
            if (desc != null) this.serviceDescription = desc;

            // 提供者信息
            JsonNode provider = root.path("provider");
            if (!provider.isMissingNode()) {
                this.providerName = provider.path("name").asText(null);
            }

            // 支持的作业控制选项
            JsonNode jobControlOptions = root.path("jobControlOptions");
            if (jobControlOptions.isArray()) {
                for (JsonNode opt : jobControlOptions) {
                    String val = opt.asText("").toLowerCase();
                    if ("async-execute".equals(val)) this.supportAsync = true;
                    if ("sync-execute".equals(val)) this.supportSync = true;
                }
            }

            // 支持的响应格式
            JsonNode formats = root.path("formats");
            if (formats.isArray()) {
                for (JsonNode fmt : formats) {
                    String mimeType = fmt.path("mediaType").asText(null);
                    if (mimeType != null) {
                        this.supportedFormats.add(mimeType);
                    }
                }
            }
        } catch (IOException e) {
            // landing page 解析失败不影响主流程
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ===== 元数据 getter =====

    public String getProviderName() {
        if (!landingParsed) parseLandingPage();
        return providerName;
    }

    public String getServiceDescription() {
        if (!landingParsed) parseLandingPage();
        return serviceDescription;
    }

    public boolean isSupportAsync() {
        if (!landingParsed) parseLandingPage();
        return supportAsync;
    }

    public boolean isSupportSync() {
        if (!landingParsed) parseLandingPage();
        return supportSync;
    }

    public List<String> getSupportedFormats() {
        if (!landingParsed) parseLandingPage();
        return Collections.unmodifiableList(supportedFormats);
    }
}
