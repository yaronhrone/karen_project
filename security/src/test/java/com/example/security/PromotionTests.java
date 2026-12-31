package com.example.security;

import com.example.security.model.Promotion;
import com.example.security.model.PromotionRequest;
import com.example.security.repository.PromotionRepository;
import com.example.security.service.PromotionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// The home page promotions strip against the real table (H2): only switched-on,
// started, not-yet-ended promotions are shown, in her order, and bad input is refused.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:promotionTestDb",
        "jwt.secret=fZSqH+uXR6rlIy8iA8i4pjExx+Z/wnI1jUmQYXxgBwE="
})
class PromotionTests {

    @Autowired
    private PromotionService service;
    @Autowired
    private PromotionRepository repository;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM promotions");
    }

    private static PromotionRequest req(String title, Boolean active, LocalDate from, LocalDate until, Integer order) {
        return new PromotionRequest(title, "טקסט", " opening10 ", null, active, from, until, order, null, null, null);
    }

    private List<String> shown() {
        return service.listActive().stream().map(Promotion::title).toList();
    }

    @Test
    void onlyActiveStartedAndNotEndedAreShown() throws Exception {
        LocalDate today = LocalDate.now();
        service.create(req("now", true, null, null, 1), null, null);
        service.create(req("off", false, null, null, 2), null, null);
        service.create(req("future", true, today.plusDays(1), null, 3), null, null);
        service.create(req("ended", true, null, today.minusDays(1), 4), null, null);
        service.create(req("last day", true, today.minusDays(5), today, 5), null, null);
        assertThat(shown()).containsExactly("now", "last day");
        assertThat(service.listAll()).hasSize(5);
    }

    @Test
    void shownInHerOrder() throws Exception {
        service.create(req("second", true, null, null, 2), null, null);
        service.create(req("first", true, null, null, 1), null, null);
        assertThat(shown()).containsExactly("first", "second");
    }

    @Test
    void couponCodeIsTrimmedAndUppercased() throws Exception {
        service.create(req("a", true, null, null, 0), null, null);
        assertThat(service.listAll().getFirst().couponCode()).isEqualTo("OPENING10");
    }

    @Test
    void updateKeepsTheOldPictureWhenNoNewOne() throws Exception {
        service.create(req("a", true, null, null, 0), null, null);
        Promotion saved = service.listAll().getFirst();
        jdbc.update("UPDATE promotions SET image = 'http://x/img.jpg', delete_img_id = 'k' WHERE id = ?", saved.id());
        service.update(saved.id(), req("b", true, null, null, 0), null, null);
        Promotion after = repository.find(saved.id());
        assertThat(after.title()).isEqualTo("b");
        assertThat(after.image()).isEqualTo("http://x/img.jpg");
    }

    @Test
    void badInputIsRefused() {
        assertThatThrownBy(() -> service.create(req(" ", true, null, null, 0), null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("יש לכתוב כותרת למבצע");
        assertThatThrownBy(() -> service.create(req("x".repeat(101), true, null, null, 0), null, null))
                .isInstanceOf(IllegalArgumentException.class);
        LocalDate d = LocalDate.now();
        assertThatThrownBy(() -> service.create(req("x", true, d, d.minusDays(1), 0), null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("תאריך הסיום קודם לתאריך ההתחלה");
        assertThatThrownBy(() -> service.update(999999, req("x", true, null, null, 0), null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("המבצע לא קיים");
    }

    @Test
    void backgroundColorMustBeAHexColor() throws Exception {
        PromotionRequest bad = new PromotionRequest("x", null, null, null, true, null, null, 0, "red", null, null);
        assertThatThrownBy(() -> service.create(bad, null, null)).isInstanceOf(IllegalArgumentException.class);
        service.create(new PromotionRequest("x", null, null, null, true, null, null, 0, "#8B6B3E", null, null), null, null);
        assertThat(service.listAll().getFirst().backgroundColor()).isEqualTo("#8B6B3E");
    }

    @Test
    void deleteRemovesIt() throws Exception {
        service.create(req("a", true, null, null, 0), null, null);
        service.delete(service.listAll().getFirst().id());
        assertThat(service.listAll()).isEmpty();
    }
}
