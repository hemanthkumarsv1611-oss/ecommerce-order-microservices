package com.hemanth.notification;

import com.hemanth.notification.NotificationStore.Notification;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationStore store;

    public NotificationController(NotificationStore store) {
        this.store = store;
    }

    /** All notifications, or one customer's with ?email=... */
    @GetMapping
    public List<Notification> list(@RequestParam(required = false) String email) {
        return email == null ? store.all() : store.forRecipient(email);
    }
}
