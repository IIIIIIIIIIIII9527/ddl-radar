package cn.ddlradar.app;

import java.io.*;
import java.net.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;
import static java.nio.charset.StandardCharsets.UTF_8;

final class DeepSeek {
    static final String URL_CHAT = "https://api.deepseek.com/chat/completions";

    static String read(InputStream input) throws IOException {
        try (InputStream in = input; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) {
                if (out.size()+n > 65536) throw new IOException();
                out.write(buf,0,n);
            }
            return out.toString("UTF-8");
        }
    }

    static JSONObject body(String prompt, String notice) throws JSONException {
        String date = Deadline.reference(notice,java.time.LocalDate.now()).format(DateTimeFormatter.ofPattern("uuuu-MM-dd E",Locale.CHINA));
        JSONArray messages = new JSONArray()
            .put(new JSONObject().put("role","system").put("content",prompt.trim()+"\n基准"+date))
            .put(new JSONObject().put("role","user").put("content",Notice.clean(notice)));
        return new JSONObject().put("model","deepseek-flash").put("messages",messages)
            .put("thinking",new JSONObject().put("type","disabled"))
            .put("response_format",new JSONObject().put("type","json_object"))
            .put("stream",false).put("max_tokens",2048);
    }

    static String steps(String response,int minutes)throws JSONException{
        JSONObject answer=content(response);
        JSONArray rows=answer.getJSONArray("steps");
        if(answer.length()!=1 || rows.length()<1 || rows.length()>8)throw new JSONException("steps");
        StringBuilder summary=new StringBuilder();
        int sum=0;
        for(int i=0;i<rows.length();i++){
            JSONArray row=rows.getJSONArray(i);
            if(row.length()!=2 || !(row.get(0) instanceof String) || !(row.get(1) instanceof Integer))
                throw new JSONException("step");
            String text=row.getString(0).trim();
            int n=row.getInt(1);
            if(text.isEmpty() || text.length()>40 || text.matches("(?s).*\\p{Cntrl}.*") || n<1 || n>minutes)
                throw new JSONException("step");
            if(i>0)summary.append('\n');
            summary.append(i+1).append(". ").append(text).append(" · ").append(n).append(" 分钟");
            sum+=n;
        }
        if(sum!=minutes)throw new JSONException("total");
        return summary.toString();
    }

    private static JSONObject content(String response) throws JSONException {
        JSONObject choice = new JSONObject(response).getJSONArray("choices").getJSONObject(0);
        if (!"stop".equals(choice.optString("finish_reason"))) throw new JSONException("incomplete");
        return new JSONObject(choice.getJSONObject("message").getString("content"));
    }

    private static void validateFields(JSONObject obj,String... fields) throws JSONException {
        if(obj.length()!=fields.length)throw new JSONException("unexpected fields");
        for(String k:fields)if(!(obj.get(k) instanceof String))throw new JSONException("invalid field");
    }

    static Task parse(String response) throws JSONException {
        JSONObject obj=content(response);
        validateFields(obj,"course","title","due");
        return new Task(0,obj.getString("course"),obj.getString("title"),obj.getString("due"),false);
    }

    static final class Draft {
        final Task task;
        final String evidence;
        Draft(Task task,String evidence){this.task=task;this.evidence=evidence;}
    }
    static List<Draft> parseMany(String response,String raw) throws JSONException {
        JSONObject root=content(response);
        boolean compact=root.has("t");
        JSONArray items=root.getJSONArray(compact?"t":"tasks");
        if(root.length()!=1 || items.length()>8)throw new JSONException("task count");
        List<Draft> result=new ArrayList<>();
        String[] pages=raw.split(java.util.regex.Pattern.quote(NoticeReview.DIVIDER),-1);
        java.time.LocalDate today=java.time.LocalDate.now();
        // A short quote can omit a later correction in the same notice.
        boolean changed=Deadline.revised(raw) || Deadline.uncertain(raw);
        Set<List<String>> seen=new HashSet<>();
        for(int i=0;i<items.length();i++){
            JSONObject o;
            if(compact){
                JSONArray row=items.getJSONArray(i);
                if(row.length()!=4 && row.length()!=5)throw new JSONException("row size");
                o=new JSONObject().put("course",row.get(0)).put("title",row.get(1))
                    .put("evidence",row.get(2)).put("details",row.get(3))
                    .put("due",row.length()==5?row.get(4):"");
            } else o=items.getJSONObject(i);
            validateFields(o,"course","title","due","evidence","details");
            String evidence=o.getString("evidence").trim();
            if(evidence.length()>160 || !raw.contains(evidence))evidence="";
            String due=o.getString("due").trim();
            int source=NoticeReview.sourceOf(pages,evidence);
            String context=source==0?raw:pages[source-1];
            java.time.LocalDate reference=Deadline.reference(context,today);
            if(source==0 || !Deadline.hasDateAndClock(evidence))due="";
            else {
                String local=Deadline.infer(evidence,reference);
                if(compact && due.isEmpty())due=local;
                else if(!local.isEmpty() && !local.equals(due))due="";
                if(!due.isEmpty()){
                    try {LocalDateTime.parse(due,Task.FORMAT);}
                    catch(java.time.DateTimeException invalid){due="";}
                }
            }
            if(changed && !due.isEmpty()){
                String scope=Deadline.scope(context,evidence,o.getString("title"));
                if(Deadline.uncertain(scope) ||
                   (Deadline.revised(scope) && !due.equals(Deadline.infer(scope,reference))))due="";
            }
            Task task=new Task(0,o.getString("course"),o.getString("title"),due,false,
                o.getString("details"),Task.DEFAULT_LEAD,false);
            if(!task.title.isEmpty() && seen.add(Arrays.asList(task.course,task.title,task.due)))
                result.add(new Draft(task,evidence));
        }
        return result;
    }

    static String error(int code) {
        switch (code) {
            case 401: case 403: return "密钥无效或没有权限，请重新设置";
            case 402: return "DeepSeek 余额不足，请检查账户";
            case 429: return "请求过于频繁，请稍后再试";
            default: return "DeepSeek 暂时无法处理请求（"+code+"），请稍后再试";
        }
    }

    static final class Reply {
        final List<Draft> drafts;
        final String usage;
        Reply(String response,String notice) throws JSONException {
            drafts=parseMany(response,notice);
            JSONObject stats=new JSONObject(response).optJSONObject("usage");
            usage=stats!=null && stats.has("total_tokens")?"本次 "+stats.optInt("total_tokens")+" tokens":"";
        }
    }
    static Reply extract(String token, String prompt, String notice) throws Exception {
        notice=Notice.clean(notice);
        if (notice.trim().isEmpty() || notice.length()>6000) throw new IllegalArgumentException();
        return new Reply(post(token,body(prompt,notice)),notice);
    }
    static String post(String token,JSONObject request) throws Exception {
        byte[] payload = request.toString().getBytes(UTF_8);
        HttpsURLConnection conn = (HttpsURLConnection)new URL(URL_CHAT).openConnection();
        try {
            conn.setInstanceFollowRedirects(false);
            conn.setUseCaches(false);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(60000);
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Authorization","Bearer "+token);
            conn.setRequestProperty("Content-Type","application/json");
            conn.setDoOutput(true);
            conn.setFixedLengthStreamingMode(payload.length);
            try (OutputStream out = conn.getOutputStream()) { out.write(payload); }
            int code = conn.getResponseCode();
            if (code!=200) throw new ApiError(error(code));
            return read(conn.getInputStream());
        } finally { conn.disconnect(); }
    }

    static final class ApiError extends IOException {
        ApiError(String message) { super(message); }
    }
}
