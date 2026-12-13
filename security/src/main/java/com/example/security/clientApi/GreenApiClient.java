package com.example.security.clientApi;

import com.example.security.model.GreenApiMessageRequest;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.net.URI;

// GreenAPI's REST endpoint bakes the instance id and its token straight into
// the URL path (not headers/query), so both are passed as @PathVariables on
// every call rather than configured once on the client.
//
// The host is not fixed either: instances created since 2023 live on their own
// host (for an id starting 7107 it is https://7107.api.greenapi.com) and the
// old api.green-api.com hangs up on them, so the caller passes the base URL
// (see WhatsAppNotificationService.apiBaseUrl). The url below is only the
// fallback Feign needs to build the client.
@FeignClient(name = "green-api", url = "https://api.green-api.com")
public interface GreenApiClient {
    @PostMapping("/waInstance{idInstance}/sendMessage/{apiTokenInstance}")
    String sendMessage(URI baseUrl, @PathVariable String idInstance, @PathVariable String apiTokenInstance,
                        @RequestBody GreenApiMessageRequest body);
}
