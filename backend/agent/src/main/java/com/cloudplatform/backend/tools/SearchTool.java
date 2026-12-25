package com.cloudplatform.backend.tools;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.select.Elements;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
@Deprecated
@Slf4j
public class SearchTool {

    private static final String DDG_HTML_ENDPOINT = "https://www.mianshiya.com/search/all?searchText=";

    @Tool(name = "SearchTool", description = """
                Search the web for up-to-date information.
                 Use this tool when you need recent news, current library/framework versions, latest documentation,or events after your knowledge cutoff.
                Input should be a concise search query such as 'Spring Boot 3.4 release notes' or 'LangChain4j tool calling'.
                Returns a numbered list of results with title, URL, and snippet.
            """)
    public String search(@P(value = "the query to search") String query) {
        if (query == null || query.isBlank()) {
            return "Error: search query must not be empty.";
        }

        List<String> questions = new ArrayList<>();
        String formBody = URLEncoder.encode(query, StandardCharsets.UTF_8);
        String url = DDG_HTML_ENDPOINT + formBody;
        Document document;
        try {
            document = Jsoup.connect(url).userAgent("Mozilla/5.0")
                    .timeout(5000)
                    .get();
        } catch (IOException e) {
           log.error("Error while searching: {}", e.getMessage());
            throw new RuntimeException(e);
        }


        Elements elements = document.select(".ant-table-cell >a");
        elements.forEach(element -> questions.add(element.text().trim()));
        return String.join("\n", questions);
    }

}
