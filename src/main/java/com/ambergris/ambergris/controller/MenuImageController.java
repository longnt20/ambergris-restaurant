package com.ambergris.ambergris.controller;

import com.ambergris.ambergris.service.MenuImageStorage;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import java.util.concurrent.TimeUnit;

@RestController
public class MenuImageController {
    private final MenuImageStorage images;

    public MenuImageController(MenuImageStorage images) { this.images = images; }

    @GetMapping("/menu-images/{fileName}")
    public ResponseEntity<Resource> image(@PathVariable String fileName) {
        var stored = images.load(fileName);
        if (stored.isEmpty()) return ResponseEntity.notFound().build();
        return ResponseEntity.ok()
                .contentType(stored.get().mediaType())
                .cacheControl(CacheControl.maxAge(1, TimeUnit.DAYS).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(stored.get().resource());
    }
}
