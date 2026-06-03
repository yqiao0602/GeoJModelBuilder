package com.geojmodelbuilder.core.resource.ogc.wps2;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.geojmodelbuilder.core.data.IData;
import com.geojmodelbuilder.core.data.impl.LiteralData;
import com.geojmodelbuilder.core.data.impl.ComplexData;
import com.geojmodelbuilder.core.data.impl.ReferenceData;
import com.geojmodelbuilder.core.instance.IInputParameter;
import com.geojmodelbuilder.core.instance.IOutputParameter;
import com.geojmodelbuilder.core.instance.impl.InputParameter;
import com.geojmodelbuilder.core.instance.impl.OutputParameter;
import com.geojmodelbuilder.core.instance.impl.ProcessInstance;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * WPS2Process 支持 OGC API - Processes (WPS 2.0) 的实现。
 * 通过 HTTP+JSON 与服务端交互，实现元数据加载、参数管理、作业提交与结果拉取。
 */
public class WPS2Process extends ProcessInstance {

    private final String processId;
    private final String baseUrl;
    private final HttpClient http;
    private final ObjectMapper mapper;
    private final List<IInputParameter> inputs = new ArrayList<>();
    private final List<IOutputParameter> outputs = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private JsonNode description;
    private JsonNode inlineExecutionResult;
    private String lastJobStatusUrl;
    private String lastJobResultsUrl;

    private static final String INLINE_JOB_ID = "__inline_execution_result__";

    /**
     * 为了在 Controller 中拿到刚才保存的 JSON 树，专门暴露一个 getter。
     */
    public JsonNode getJsonDescription() {
        return this.description;
    }

    public WPS2Process(String baseUrl, String processId) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl : baseUrl + "/";
        this.processId = processId;
        setName(processId);
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.mapper = new ObjectMapper();
    }

    /**
     * 使用共享 HttpClient 构造（推荐，减少连接开销）。
     */
    public WPS2Process(String baseUrl, String processId, HttpClient sharedHttp) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl : baseUrl + "/";
        this.processId = processId;
        setName(processId);
        this.http = sharedHttp;
        this.mapper = new ObjectMapper();
    }

    public String getBaseUrl() {
        return baseUrl;
    }


    /**
     * 从远端 /processes/{processId} 加载并解析 JSON 描述（HTTP 请求）。
     */
    public void loadDescription() {
        errors.clear();
        description = null;
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "processes/" + processId))
                    .header("Accept", "application/json")
                    .GET().build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                errors.add("Failed to load description: HTTP " + resp.statusCode());
                return;
            }
            JsonNode body = mapper.readTree(resp.body());
            parseDescriptionJson(body);
        } catch (IOException e) {
            errors.add("Exception loading description: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            errors.add("Description loading interrupted: " + e.getMessage());
        }
    }

    /**
     * 从已有的 JsonNode 解析流程描述（不从远端 HTTP 加载）。
     * 用于从 DB 缓存快速重建 WPS2Process，避免重复网络请求。
     *
     * @param descNode 流程描述的 JSON 节点
     */
    public void loadDescriptionFromJson(JsonNode descNode) {
        if (descNode == null) return;
        errors.clear();
        parseDescriptionJson(descNode);
    }

    /**
     * 解析流程描述 JSON，提取 inputs/outputs 参数定义
     */
    private void parseDescriptionJson(JsonNode body) {
        description = body;
        inputs.clear();
        outputs.clear();

        String desc = body.path("description").asText(null);
        if (desc == null || desc.isEmpty()) {
            desc = body.path("abstract").asText(null);
        }
        if (desc != null && !desc.isEmpty()) {
            setDescription(desc);
        }

        String parsedTitle = body.path("title").asText(null);
        if (parsedTitle != null && !parsedTitle.isEmpty()) {
            setTitle(parsedTitle);
        }

        parseInputDefinitions(body.path("inputs"));
        parseOutputDefinitions(body.path("outputs"));
    }

    private void parseInputDefinitions(JsonNode inputDefs) {
        if (inputDefs == null || inputDefs.isMissingNode() || inputDefs.isNull()) {
            return;
        }
        if (inputDefs.isArray()) {
            for (JsonNode inDef : inputDefs) {
                parseInputDefinition(inDef.path("id").asText(null), inDef);
            }
            return;
        }
        if (inputDefs.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = inputDefs.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                parseInputDefinition(entry.getKey(), entry.getValue());
            }
        }
    }

    private void parseOutputDefinitions(JsonNode outputDefs) {
        if (outputDefs == null || outputDefs.isMissingNode() || outputDefs.isNull()) {
            return;
        }
        if (outputDefs.isArray()) {
            for (JsonNode outDef : outputDefs) {
                parseOutputDefinition(outDef.path("id").asText(null), outDef);
            }
            return;
        }
        if (outputDefs.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = outputDefs.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                parseOutputDefinition(entry.getKey(), entry.getValue());
            }
        }
    }

    private void parseInputDefinition(String id, JsonNode inDef) {
        id = resolveDefinitionId(id, inDef);
        if (id == null || id.isEmpty()) {
            return;
        }
        JsonNode schemaNode = schemaNode(inDef);
        boolean literal = isLiteralDefinition(inDef, schemaNode);
        IInputParameter param = createInput(id, literal);
        applySchemaMetadata(param.getData(), schemaNode, literal);
        applyFormatMetadata(param.getData(), inDef);
        if (param instanceof InputParameter) {
            ((InputParameter) param).setDescription(descriptionText(inDef));
        }
    }

    private void parseOutputDefinition(String id, JsonNode outDef) {
        id = resolveDefinitionId(id, outDef);
        if (id == null || id.isEmpty()) {
            return;
        }
        JsonNode schemaNode = schemaNode(outDef);
        boolean literal = isLiteralDefinition(outDef, schemaNode);
        IOutputParameter param = createOutput(id, literal);
        applySchemaMetadata(param.getData(), schemaNode, literal);
        applyFormatMetadata(param.getData(), outDef);
        if (param instanceof OutputParameter) {
            ((OutputParameter) param).setDescription(descriptionText(outDef));
        }
    }

    private String resolveDefinitionId(String fallbackId, JsonNode def) {
        String id = def.path("id").asText(fallbackId);
        if (id == null || id.isEmpty()) {
            id = def.path("identifier").asText(fallbackId);
        }
        return id;
    }

    private JsonNode schemaNode(JsonNode def) {
        JsonNode schemaNode = def.path("schema");
        return schemaNode.isMissingNode() || schemaNode.isNull() ? def : schemaNode;
    }

    private boolean isLiteralDefinition(JsonNode def, JsonNode schemaNode) {
        if (def != null && def.has("formats")) {
            return false;
        }
        if (def != null && (hasNonEmptyText(def, "mediaType")
                || hasNonEmptyText(def, "mimeType")
                || hasNonEmptyText(def, "contentMediaType"))) {
            return false;
        }
        return isLiteralSchema(schemaNode);
    }

    private String descriptionText(JsonNode def) {
        String text = def.path("description").asText(null);
        if (text == null || text.isEmpty()) {
            text = def.path("title").asText(null);
        }
        return text;
    }

    private void applySchemaMetadata(IData data, JsonNode schemaNode, boolean literal) {
        if (data == null) {
            return;
        }
        if (schemaNode == null || schemaNode.isMissingNode() || schemaNode.isNull()) {
            return;
        }
        if (literal) {
            String type = firstTextual(schemaNode, "type");
            if (type != null) {
                data.setType(type);
            }
        } else {
            String mediaType = firstTextual(schemaNode, "mediaType", "contentMediaType", "type");
            if (mediaType != null) {
                data.setType(mediaType);
            }
        }
    }

    private void applyFormatMetadata(IData data, JsonNode defNode) {
        if (data == null || defNode == null || defNode.isMissingNode() || defNode.isNull()) {
            return;
        }
        String mediaType = firstTextual(defNode, "mediaType", "mimeType", "contentMediaType");
        if (mediaType == null) {
            mediaType = firstFormatText(defNode, "mediaType", "mimeType");
        }
        if (mediaType != null) {
            data.setType(mediaType);
        }
    }

    private String firstFormatText(JsonNode defNode, String... fields) {
        JsonNode formats = defNode.path("formats");
        if (formats.isArray()) {
            for (JsonNode format : formats) {
                for (String field : fields) {
                    JsonNode child = format.path(field);
                    if (child.isTextual() && !child.asText().isEmpty()) {
                        return child.asText();
                    }
                }
            }
        }
        JsonNode defaultFormat = defNode.path("defaultFormat");
        if (defaultFormat.isObject()) {
            for (String field : fields) {
                JsonNode child = defaultFormat.path(field);
                if (child.isTextual() && !child.asText().isEmpty()) {
                    return child.asText();
                }
            }
        }
        return null;
    }

    private boolean isLiteralSchema(JsonNode schemaNode) {
        // 空/null schema 默认为 literal
        if (schemaNode == null || schemaNode.isMissingNode() || schemaNode.isNull()) {
            return true;
        }
        // 有 mediaType 或 href 的是复杂数据
        if (hasNonEmptyText(schemaNode, "mediaType")
                || hasNonEmptyText(schemaNode, "contentMediaType")
                || hasNonEmptyText(schemaNode, "href")
                || hasNonEmptyText(schemaNode, "contentEncoding")) {
            return false;
        }
        // 有 $ref 引用的为复杂数据
        if (hasNonEmptyText(schemaNode, "$ref")) {
            return false;
        }
        // JSON Schema 组合关键字：不是简单的 literal
        for (String kw : new String[]{"oneOf", "anyOf", "allOf", "not"}) {
            if (schemaNode.has(kw)) {
                return false;
            }
        }
        // type 字段判断
        JsonNode typeNode = schemaNode.path("type");
        if (typeNode.isTextual()) {
            String type = typeNode.asText("").toLowerCase(Locale.ROOT);
            switch (type) {
                case "string":
                case "number":
                case "integer":
                case "boolean":
                    return true;
                case "array":
                case "object":
                    return false;
                default:
                    break;
            }
        } else if (typeNode.isArray()) {
            // type 为数组 ["string", "null"] 时，取第一个非 null 类型判断
            for (JsonNode t : typeNode) {
                String tVal = t.asText("").toLowerCase(Locale.ROOT);
                if (!"null".equals(tVal)) {
                    return isLiteralSchemaViaTypeString(tVal);
                }
            }
        }
        // 结构指示器：有 properties/items/additionalProperties 的是复杂类型
        if (schemaNode.has("properties") || schemaNode.has("items")
                || schemaNode.has("additionalProperties") || schemaNode.has("patternProperties")) {
            return false;
        }
        // 有 format 且不是标准文字格式的，倾向复杂类型
        String format = schemaNode.path("format").asText("").toLowerCase(Locale.ROOT);
        if (!format.isEmpty() && !"date-time".equals(format) && !"date".equals(format)
                && !"time".equals(format) && !"email".equals(format) && !"uri".equals(format)) {
            return false;
        }
        // 默认按 literal 处理
        return true;
    }

    private boolean isLiteralSchemaViaTypeString(String type) {
        switch (type) {
            case "string":
            case "number":
            case "integer":
            case "boolean":
                return true;
            default:
                return false;
        }
    }

    private boolean hasNonEmptyText(JsonNode node, String field) {
        if (node == null) {
            return false;
        }
        JsonNode child = node.path(field);
        return child.isTextual() && !child.asText().isEmpty();
    }

    private String firstTextual(JsonNode node, String... fields) {
        if (node == null) {
            return null;
        }
        for (String field : fields) {
            JsonNode child = node.path(field);
            if (child.isTextual() && !child.asText().isEmpty()) {
                return child.asText();
            }
        }
        return null;
    }


    /**
     * 创建一个输入参数槽位
     */
    public IInputParameter createInput(String identifier, boolean isLiteral) {
        inputs.removeIf(in -> identifier.equals(in.getName()));
        InputParameter ip = new InputParameter(this);
        ip.setName(identifier);
        IData data = isLiteral ? new LiteralData() : new ComplexData();
        ip.setData(data);
        inputs.add(ip);
        return ip;
    }


    /**
     * 创建一个输出参数槽位
     */
    public IOutputParameter createOutput(String identifier, boolean isLiteral) {
        outputs.removeIf(out -> identifier.equals(out.getName()));
        OutputParameter op = new OutputParameter(this);
        op.setName(identifier);
        IData data = isLiteral ? new LiteralData() : new ComplexData();
        op.setData(data);
        outputs.add(op);
        return op;
    }

    @Override
    public List<IInputParameter> getInputs() {
        return inputs;
    }

    @Override
    public List<IOutputParameter> getOutputs() {
        return outputs;
    }

    @Override
    public IInputParameter getInput(String name) {
        if (name == null) {
            return null;
        }
        for (IInputParameter input : inputs) {
            if (name.equals(input.getName())) {
                return input;
            }
        }
        return null;
    }

    @Override
    public IOutputParameter getOutput(String name) {
        if (name == null) {
            return null;
        }
        for (IOutputParameter output : outputs) {
            if (name.equals(output.getName())) {
                return output;
            }
        }
        return null;
    }

    /**
     * 检查所有必填输入是否已赋值
     */
    @Override
    public boolean canExecute() {
        errors.clear();
        if (baseUrl == null || baseUrl.isEmpty()) {
            errors.add("Service url is missing.");
            return false;
        }
        if (processId == null || processId.isEmpty()) {
            errors.add("Process identifier is missing.");
            return false;
        }
        if (description == null && inputs.isEmpty()) {
            loadDescription();
            if (description == null && inputs.isEmpty()) {
                errors.add("Fail to get the description");
                return false;
            }
        }
        for (IInputParameter in : inputs) {
            if (in.getData() == null || in.getData().getValue() == null) {
                errors.add("Missing input: " + in.getName());
                return false;
            }
        }
        return true;
    }

    /**
     * 对齐 WPS 1.0 的 execute() 语义：提交、轮询、拉取结果并回填 outputs。
     */
    @Override
    public boolean execute() {
        errors.clear();
        inlineExecutionResult = null;
        lastJobStatusUrl = null;
        lastJobResultsUrl = null;

        if (description == null && inputs.isEmpty()) {
            loadDescription();
            if (description == null && inputs.isEmpty()) {
                errors.add("Fail to get the description");
                return false;
            }
        }

        String jobId = submitJob();
        if (jobId == null || jobId.isEmpty()) {
            if (errors.isEmpty()) {
                errors.add("Fail to submit the execute request.");
            }
            return false;
        }

        JsonNode resultNode;
        if (INLINE_JOB_ID.equals(jobId)) {
            resultNode = inlineExecutionResult;
        } else {
            JsonNode finalNode = waitForCompletion(jobId);
            if (finalNode == null) {
                return false;
            }
            if (isFailedTerminal(finalNode)) {
                errors.add("Fail to execute this process: " + finalNode.toString());
                return false;
            }
            resultNode = fetchJobResults(jobId);
            if (resultNode == null) {
                resultNode = finalNode;
            }
        }

        if (resultNode == null) {
            errors.add("There is no output in the response.");
            return false;
        }

        fetchOutputs(resultNode);
        if (!hasParsedOutputValues()) {
            errors.add("There is no output in the response.");
            return false;
        }
        return true;
    }

    /**
     * 提交作业到 /processes/{id}/jobs，使用异步执行模式（Prefer: respond-async），返回 jobId 或 null。
     */
    public String submitJob() {
        if (!canExecute()) return null;

        List<String> submitErrors = new ArrayList<>();
        try {
            HttpResponse<String> standardResp = postExecution(
                    baseUrl + "processes/" + processId + "/execution",
                    buildStandardExecuteBody());
            String jobId = handleSubmitResponse(standardResp);
            if (jobId != null) {
                errors.clear();
                return jobId;
            }
            submitErrors.add("Standard execution failed: HTTP " + standardResp.statusCode()
                    + ", body: " + standardResp.body());
        } catch (IOException e) {
            submitErrors.add("Exception submitting standard execution: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            submitErrors.add("Standard execution interrupted: " + e.getMessage());
            errors.addAll(submitErrors);
            return null;
        }

        try {
            HttpResponse<String> legacyResp = postExecution(
                    baseUrl + "processes/" + processId + "/jobs",
                    buildLegacyExecuteBody());
            String jobId = handleSubmitResponse(legacyResp);
            if (jobId != null) {
                errors.clear();
                return jobId;
            }
            submitErrors.add("Legacy job submission failed: HTTP " + legacyResp.statusCode()
                    + ", body: " + legacyResp.body());
        } catch (IOException e) {
            submitErrors.add("Exception submitting legacy job: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            submitErrors.add("Legacy job submission interrupted: " + e.getMessage());
        }

        errors.addAll(submitErrors);
        return null;
    }

    private ObjectNode buildStandardExecuteBody() {
        ObjectNode body = mapper.createObjectNode();
        ObjectNode inputsNode = mapper.createObjectNode();
        for (IInputParameter in : inputs) {
            inputsNode.set(in.getName(), inputValueNode(in.getData()));
        }
        body.set("inputs", inputsNode);

        ObjectNode outputsNode = mapper.createObjectNode();
        for (IOutputParameter output : outputs) {
            ObjectNode out = mapper.createObjectNode();
            IData data = output.getData();
            out.put("transmissionMode", data instanceof ComplexData ? "reference" : "value");
            outputsNode.set(output.getName(), out);
        }
        if (outputsNode.size() > 0) {
            body.set("outputs", outputsNode);
            body.put("response", "document");
        }
        return body;
    }

    private ObjectNode buildLegacyExecuteBody() {
        ObjectNode body = mapper.createObjectNode();
        ArrayNode arr = mapper.createArrayNode();
        for (IInputParameter in : inputs) {
            ObjectNode node = mapper.createObjectNode();
            node.put("id", in.getName());
            IData data = in.getData();
            Object val = data.getValue();

            if (data instanceof ReferenceData) {
                ReferenceData refData = (ReferenceData) data;
                node.put("href", val.toString());
                if (refData.getMimeType() != null) {
                    node.put("mediaType", refData.getMimeType());
                }
            } else if (data instanceof ComplexData) {
                ComplexData cData = (ComplexData) data;
                String valStr = val.toString();
                if (looksLikeUrl(valStr)) {
                    node.put("href", valStr);
                } else {
                    ObjectNode inlineNode = mapper.createObjectNode();
                    inlineNode.set("value", valueToJson(val));
                    if (cData.getMimeType() != null) {
                        inlineNode.put("mediaType", cData.getMimeType());
                    }
                    node.set("inlineValue", inlineNode);
                }
                if (cData.getMimeType() != null && !node.has("mediaType")) {
                    node.put("mediaType", cData.getMimeType());
                }
            } else {
                node.set("value", valueToJson(val));
            }
            arr.add(node);
        }
        body.set("inputs", arr);

        ObjectNode outputsNode = mapper.createObjectNode();
        outputsNode.put("transmissionMode", "reference");
        body.set("outputs", outputsNode);
        return body;
    }

    private JsonNode inputValueNode(IData data) {
        Object val = data.getValue();
        if (data instanceof ReferenceData || (data instanceof ComplexData && looksLikeUrl(String.valueOf(val)))) {
            ObjectNode refNode = mapper.createObjectNode();
            refNode.put("href", String.valueOf(val));
            String mediaType = data.getType();
            if (mediaType != null && !mediaType.isEmpty()) {
                refNode.put("mediaType", mediaType);
            }
            return refNode;
        }
        if (data instanceof ComplexData) {
            ObjectNode complexNode = mapper.createObjectNode();
            complexNode.set("value", valueToJson(val));
            String mediaType = data.getType();
            if (mediaType != null && !mediaType.isEmpty()) {
                complexNode.put("mediaType", mediaType);
            }
            return complexNode;
        }
        return valueToJson(val);
    }

    private JsonNode valueToJson(Object value) {
        if (value == null) {
            return mapper.nullNode();
        }
        if (value instanceof JsonNode) {
            return (JsonNode) value;
        }
        if (value instanceof String) {
            String text = ((String) value).trim();
            if ((text.startsWith("{") && text.endsWith("}"))
                    || (text.startsWith("[") && text.endsWith("]"))) {
                try {
                    return mapper.readTree(text);
                } catch (IOException ignored) {
                    // 保留原始字符串；WPS 1.0 也是按字符串传递 literal/complex 引用值。
                }
            }
        }
        return mapper.valueToTree(value);
    }

    private HttpResponse<String> postExecution(String url, ObjectNode body)
            throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("Prefer", "respond-async")
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                .build();
        return http.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private String handleSubmitResponse(HttpResponse<String> resp) throws IOException {
        int status = resp.statusCode();
        if (status != 200 && status != 201 && status != 202) {
            return null;
        }

        lastJobStatusUrl = absoluteUrl(resp.headers().firstValue("Location").orElse(null));
        JsonNode body = parseBody(resp.body());
        if (body != null) {
            rememberJobLinks(body);
            String state = jobState(body);
            if (status != 202 && hasResultPayload(body)
                    && (status == 200 || state.isEmpty() || isSuccessfulState(state))) {
                inlineExecutionResult = body;
                return INLINE_JOB_ID;
            }
            String jobId = extractJobId(body);
            if (jobId != null && !jobId.isEmpty()) {
                return jobId;
            }
            if (hasResultPayload(body)) {
                inlineExecutionResult = body;
                return INLINE_JOB_ID;
            }
        }

        if (lastJobStatusUrl != null) {
            String idFromLocation = lastPathSegment(lastJobStatusUrl);
            return idFromLocation == null || idFromLocation.isEmpty() ? lastJobStatusUrl : idFromLocation;
        }
        return null;
    }

    private JsonNode parseBody(String body) throws IOException {
        if (body == null || body.trim().isEmpty()) {
            return null;
        }
        return mapper.readTree(body);
    }

    private String extractJobId(JsonNode body) {
        String jobId = firstTextual(body, "jobID", "jobId", "jobid", "id");
        if (jobId != null) {
            return jobId;
        }
        String location = firstTextual(body, "location", "statusLocation");
        if (location != null) {
            lastJobStatusUrl = absoluteUrl(location);
            return lastPathSegment(lastJobStatusUrl);
        }
        return null;
    }

    private void rememberJobLinks(JsonNode body) {
        JsonNode links = body.path("links");
        if (!links.isArray()) {
            return;
        }
        for (JsonNode link : links) {
            String rel = link.path("rel").asText("").toLowerCase(Locale.ROOT);
            String href = absoluteUrl(link.path("href").asText(null));
            if (href == null) {
                continue;
            }
            if ("self".equals(rel) || "status".equals(rel) || "monitor".equals(rel)) {
                lastJobStatusUrl = href;
            } else if ("results".equals(rel) || "result".equals(rel)) {
                lastJobResultsUrl = href;
            }
        }
    }

    private boolean hasResultPayload(JsonNode body) {
        return body.has("outputs") || body.has("results") || hasKnownOutputField(body);
    }

    private boolean hasKnownOutputField(JsonNode body) {
        if (!body.isObject()) {
            return false;
        }
        for (IOutputParameter output : outputs) {
            if (body.has(output.getName())) {
                return true;
            }
        }
        return false;
    }

    private String absoluteUrl(String href) {
        if (href == null || href.isEmpty()) {
            return null;
        }
        URI uri = URI.create(href);
        if (uri.isAbsolute()) {
            return href;
        }
        return URI.create(baseUrl).resolve(uri).toString();
    }

    private String lastPathSegment(String url) {
        if (url == null || url.isEmpty()) {
            return null;
        }
        String path = URI.create(url).getPath();
        if (path == null || path.isEmpty()) {
            return null;
        }
        int slash = path.lastIndexOf('/');
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    /**
     * 判断字符串是否看起来像 URL
     */
    public static boolean looksLikeUrl(String value) {
        if (value == null || value.isEmpty()) {
            return false;
        }
        String lower = value.toLowerCase(Locale.ROOT);
        return lower.startsWith("http://") || lower.startsWith("https://")
                || lower.startsWith("file://") || lower.startsWith("ftp://");
    }

    /**
     * 默认轮询超时（毫秒）
     */
    private static final long DEFAULT_POLL_TIMEOUT_MS = 300_000; // 5 分钟

    /**
     * 默认轮询间隔（毫秒）
     */
    private static final long DEFAULT_POLL_INTERVAL_MS = 1000;

    /**
     * 轮询 /jobs/{jobId} 直至完成，返回最终状态节点。
     * 使用默认超时时间 5 分钟。
     */
    public JsonNode waitForCompletion(String jobId) {
        return waitForCompletion(jobId, DEFAULT_POLL_TIMEOUT_MS);
    }

    /**
     * 轮询 /jobs/{jobId} 直至完成，返回最终状态节点。
     *
     * @param jobId          作业 ID
     * @param timeoutMillis  超时时间（毫秒）
     * @return 最终状态 JSON 节点，超时或出错返回 null
     */
    public JsonNode waitForCompletion(String jobId, long timeoutMillis) {
        long startTime = System.currentTimeMillis();
        List<String> pollUrls = jobStatusUrls(jobId);
        try {
            while (true) {
                // 检查超时
                if (System.currentTimeMillis() - startTime > timeoutMillis) {
                    errors.add("Job polling timed out after " + timeoutMillis + " ms");
                    return null;
                }

                JsonNode jn = null;
                List<String> pollErrors = new ArrayList<>();
                for (String url : pollUrls) {
                    HttpRequest req = HttpRequest.newBuilder()
                            .uri(URI.create(url))
                            .header("Accept", "application/json")
                            .GET().build();
                    HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());

                    if (resp.statusCode() == 200) {
                        jn = mapper.readTree(resp.body());
                        rememberJobLinks(jn);
                        break;
                    }
                    pollErrors.add("HTTP " + resp.statusCode() + " from " + url);
                }

                if (jn == null) {
                    errors.add("Job polling failed: " + String.join("; ", pollErrors));
                    return null;
                }

                String state = jobState(jn);

                switch (state) {
                    case "successful":
                    case "succeeded":
                    case "success":
                    case "finished":
                    case "failed":
                    case "dismissed":
                    case "canceled":
                    case "cancelled":
                        return jn;
                    case "accepted":
                    case "created":
                    case "running":
                    case "started":
                    case "processing":
                        // 继续轮询
                        break;
                    default:
                        errors.add("Unknown job state: " + state);
                        return null;
                }

                Thread.sleep(DEFAULT_POLL_INTERVAL_MS);
            }
        } catch (IOException e) {
            errors.add("Exception polling job: " + e.getMessage());
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            errors.add("Job polling interrupted: " + e.getMessage());
            return null;
        }
    }

    private List<String> jobStatusUrls(String jobId) {
        List<String> urls = new ArrayList<>();
        addUrl(urls, lastJobStatusUrl);
        if (looksLikeUrl(jobId)) {
            addUrl(urls, jobId);
        } else {
            addUrl(urls, baseUrl + "jobs/" + jobId);
            addUrl(urls, baseUrl + "processes/" + processId + "/jobs/" + jobId);
        }
        return urls;
    }

    private List<String> jobResultUrls(String jobId) {
        List<String> urls = new ArrayList<>();
        addUrl(urls, lastJobResultsUrl);
        if (looksLikeUrl(jobId)) {
            addUrl(urls, jobId.endsWith("/") ? jobId + "results" : jobId + "/results");
        } else {
            addUrl(urls, baseUrl + "jobs/" + jobId + "/results");
            addUrl(urls, baseUrl + "processes/" + processId + "/jobs/" + jobId + "/results");
        }
        return urls;
    }

    private void addUrl(List<String> urls, String url) {
        if (url != null && !url.isEmpty() && !urls.contains(url)) {
            urls.add(url);
        }
    }

    private String jobState(JsonNode node) {
        JsonNode status = node.path("status");
        String state;
        if (status.isObject()) {
            state = status.path("state").asText("");
        } else {
            state = status.asText("");
        }
        if (state == null || state.isEmpty()) {
            state = node.path("state").asText("");
        }
        if (state == null || state.isEmpty()) {
            state = node.path("jobStatus").asText("");
        }
        return state == null ? "" : state.toLowerCase(Locale.ROOT);
    }

    private boolean isFailedTerminal(JsonNode node) {
        String state = jobState(node);
        return "failed".equals(state)
                || "dismissed".equals(state)
                || "canceled".equals(state)
                || "cancelled".equals(state);
    }

    private boolean isSuccessfulState(String state) {
        return "successful".equals(state)
                || "succeeded".equals(state)
                || "success".equals(state)
                || "finished".equals(state);
    }

    private JsonNode fetchJobResults(String jobId) {
        List<String> resultErrors = new ArrayList<>();
        for (String url : jobResultUrls(jobId)) {
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .header("Accept", "application/json")
                        .GET().build();
                HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() == 200) {
                    JsonNode result = mapper.readTree(resp.body());
                    rememberJobLinks(result);
                    return result;
                }
                resultErrors.add("HTTP " + resp.statusCode() + " from " + url);
            } catch (IOException e) {
                resultErrors.add("Exception fetching " + url + ": " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                errors.add("Job result fetching interrupted: " + e.getMessage());
                return null;
            }
        }
        return null;
    }

    /**
     * 从作业结果节点提取所有 outputs。
     * 对齐 WPS 1.0 parseResponse() 的行为：
     * - href 输出 → 创建 ReferenceData（含 mimeType, encoding, schema）
     * - 纯 value 输出 → 根据已定义的输出槽位类型赋值
     */
    public void fetchOutputs(JsonNode jobNode) {
        if (jobNode == null || jobNode.isMissingNode() || jobNode.isNull()) {
            return;
        }

        JsonNode resultNode = jobNode;
        if (jobNode.has("outputs")) {
            resultNode = jobNode.path("outputs");
        } else if (jobNode.has("results")) {
            resultNode = jobNode.path("results");
        } else if (jobNode.isObject()) {
            if (!outputs.isEmpty() && !hasKnownOutputField(jobNode)) {
                return;
            }
            if (outputs.isEmpty() && looksLikeJobStatusResponse(jobNode)) {
                return;
            }
        }

        if (resultNode.isArray()) {
            for (JsonNode out : resultNode) {
                String id = out.path("id").asText(null);
                if (id == null || id.isEmpty()) {
                    id = out.path("identifier").asText(null);
                }
                parseOutputValue(id, out);
            }
            return;
        }

        if (resultNode.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = resultNode.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                parseOutputValue(entry.getKey(), entry.getValue());
            }
        }
    }

    private void parseOutputValue(String id, JsonNode out) {
        if (id == null || id.isEmpty() || out == null || out.isMissingNode() || out.isNull()) {
            return;
        }

        IOutputParameter outputParam = getOutput(id);
        if (outputParam == null) {
            outputParam = createOutput(id, !looksReferenceOutput(out) && out.isValueNode());
        }

        if (looksReferenceOutput(out)) {
            ReferenceData refData = new ReferenceData();
            JsonNode hrefNode = firstExistingNode(out, "href", "reference");
            if (hrefNode == null && out.isTextual() && looksLikeUrl(out.asText())) {
                hrefNode = out;
            }
            if (hrefNode == null || hrefNode.isNull()) {
                return;
            }
            refData.setReference(hrefNode.asText());
            String mimeType = firstTextual(out, "mediaType", "mimeType", "contentMediaType");
            if (mimeType != null) refData.setMimeType(mimeType);
            String encoding = firstTextual(out, "encoding", "contentEncoding");
            if (encoding != null) refData.setEncoding(encoding);
            String schema = firstTextual(out, "schema", "$schema");
            if (schema != null) refData.setSchema(schema);
            outputParam.setData(refData);
            return;
        }

        JsonNode val = firstExistingNode(out, "value", "inlineValue");
        if (val == null) {
            val = out;
        }
        if (val == null || val.isNull()) {
            return;
        }

        IData existingData = outputParam.getData();
        if (existingData == null) {
            existingData = val.isValueNode() ? new LiteralData() : new ComplexData();
            outputParam.setData(existingData);
        }
        existingData.setValue(val.isValueNode() ? val.asText() : val.toString());
    }

    private boolean looksReferenceOutput(JsonNode out) {
        if (out == null || out.isMissingNode() || out.isNull()) {
            return false;
        }
        return out.has("href")
                || out.has("reference")
                || (out.isTextual() && looksLikeUrl(out.asText()));
    }

    private JsonNode firstExistingNode(JsonNode node, String... fields) {
        if (node == null) {
            return null;
        }
        for (String field : fields) {
            JsonNode child = node.path(field);
            if (!child.isMissingNode()) {
                return child;
            }
        }
        return null;
    }

    private boolean hasParsedOutputValues() {
        for (IOutputParameter output : outputs) {
            if (output.getData() != null && output.getData().getValue() != null) {
                return true;
            }
        }
        return false;
    }

    private boolean looksLikeJobStatusResponse(JsonNode node) {
        return node.has("status")
                || node.has("state")
                || node.has("jobID")
                || node.has("jobId")
                || node.has("progress")
                || node.has("links");
    }

    /**
     * 获取错误列表
     */
    public List<String> getErrors() {
        return errors;
    }

    @Override
    public String getErrInfo() {
        if (errors.isEmpty()) {
            return super.getErrInfo();
        }
        String parentErrors = super.getErrInfo();
        String currentErrors = String.join("\n", errors);
        if (parentErrors == null || parentErrors.isEmpty()) {
            return currentErrors;
        }
        return parentErrors + "\n" + currentErrors;
    }

    /**
     * 获取流程标识符
     */
    public String getProcessId() {
        return processId;
    }

    /**
     * 设置流程标题
     */
    private String title;

    public void setTitle(String title) {
        this.title = title;
    }

    public String getTitle() {
        return this.title;
    }

    @Override
    public ObjectNode toJson(ObjectMapper mapper) {
        ObjectNode root = super.toJson(mapper);
        root.put("type", "WPS2");
        root.put("processId", processId);
        root.put("baseUrl", baseUrl);
        root.put("title", title != null ? title : "");

        // 覆盖父类的简单序列化，为每个 input/output 添加 dataType 标记，
        // 以便 fromJson 可以精确还原 ReferenceData / ComplexData / LiteralData
        ArrayNode inArr = mapper.createArrayNode();
        for (IInputParameter in : getInputs()) {
            ObjectNode inNode = mapper.createObjectNode();
            inNode.put("name", in.getName());
            IData d = in.getData();
            if (d instanceof ReferenceData) {
                inNode.put("dataType", "reference");
            } else if (d instanceof ComplexData) {
                inNode.put("dataType", "complex");
            } else {
                inNode.put("dataType", "literal");
            }
            if (d.getType() != null) {
                inNode.put("type", d.getType());
            }
            Object val = d.getValue();
            if (val != null) {
                inNode.putPOJO("value", val);
            }
            inArr.add(inNode);
        }
        root.set("inputs", inArr);

        ArrayNode outArr = mapper.createArrayNode();
        for (IOutputParameter out : getOutputs()) {
            ObjectNode outNode = mapper.createObjectNode();
            outNode.put("name", out.getName());
            IData d = out.getData();
            if (d instanceof ReferenceData) {
                outNode.put("dataType", "reference");
            } else if (d instanceof ComplexData) {
                outNode.put("dataType", "complex");
            } else {
                outNode.put("dataType", "literal");
            }
            if (d.getType() != null) {
                outNode.put("type", d.getType());
            }
            Object val = d.getValue();
            if (val != null) {
                outNode.putPOJO("value", val);
            }
            outArr.add(outNode);
        }
        root.set("outputs", outArr);

        return root;
    }

    /**
     * 从 JSON ObjectNode 恢复 WPS2Process 实例。
     * 解析 baseUrl、processId、title，并反序列化 inputs/outputs 及其数据值和类型。
     *
     * @param node 序列化后的 JSON 节点（通常由 toJson 产生）
     * @return 恢复后的 WPS2Process 实例
     */
    public static WPS2Process fromJson(ObjectNode node) {
        String baseUrl = node.path("baseUrl").asText();
        String id = node.path("processId").asText();
        WPS2Process proc = new WPS2Process(baseUrl, id);

        // 恢复 title
        String title = node.path("title").asText(null);
        if (title != null && !title.isEmpty()) {
            proc.setTitle(title);
        }

        // 恢复 name（用于 ProcessInstance 基类）
        String name = node.path("name").asText(null);
        if (name != null && !name.isEmpty()) {
            proc.setName(name);
        }

        // 解析 inputs
        JsonNode inputsArr = node.path("inputs");
        if (inputsArr.isArray()) {
            for (JsonNode inNode : inputsArr) {
                String inputName = inNode.path("name").asText(null);
                if (inputName == null || inputName.isEmpty()) {
                    continue;
                }
                String dataType = inNode.path("dataType").asText("literal");
                boolean isLiteral = "literal".equals(dataType);
                IInputParameter ip = proc.createInput(inputName, isLiteral);

                // 根据 dataType 恢复正确的数据子类
                if ("reference".equals(dataType)) {
                    ReferenceData refData = new ReferenceData();
                    JsonNode hrefNode = inNode.path("value");
                    if (!hrefNode.isMissingNode() && !hrefNode.isNull()) {
                        refData.setValue(hrefNode.asText());
                    }
                    ip.setData(refData);
                } else {
                    JsonNode valNode = inNode.path("value");
                    if (valNode != null && !valNode.isNull()) {
                        ip.getData().setValue(valNode.isValueNode() ? valNode.asText() : valNode.toString());
                    }
                }
                // 恢复 type 信息
                String type = inNode.path("type").asText(null);
                if (type != null && !type.isEmpty()) {
                    ip.getData().setType(type);
                }
            }
        }

        // 解析 outputs
        JsonNode outputsArr = node.path("outputs");
        if (outputsArr.isArray()) {
            for (JsonNode outNode : outputsArr) {
                String outputName = outNode.path("name").asText(null);
                if (outputName == null || outputName.isEmpty()) {
                    continue;
                }
                String dataType = outNode.path("dataType").asText("literal");
                boolean isLiteral = "literal".equals(dataType);
                IOutputParameter op = proc.createOutput(outputName, isLiteral);

                if ("reference".equals(dataType)) {
                    ReferenceData refData = new ReferenceData();
                    JsonNode hrefNode = outNode.path("value");
                    if (!hrefNode.isMissingNode() && !hrefNode.isNull()) {
                        refData.setValue(hrefNode.asText());
                    }
                    op.setData(refData);
                } else {
                    JsonNode valNode = outNode.path("value");
                    if (valNode != null && !valNode.isNull()) {
                        op.getData().setValue(valNode.isValueNode() ? valNode.asText() : valNode.toString());
                    }
                }
                String type = outNode.path("type").asText(null);
                if (type != null && !type.isEmpty()) {
                    op.getData().setType(type);
                }
            }
        }

        return proc;
    }
}
