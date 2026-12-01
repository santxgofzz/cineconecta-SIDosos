package co.edu.icesi.cineconecta.catalog;

import co.edu.icesi.cineconecta.common.security.CurrentAccount;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
public class CatalogController {
    private final CatalogService catalog;
    private final CurrentAccount accounts;

    public CatalogController(CatalogService catalog, CurrentAccount accounts) {
        this.catalog = catalog;
        this.accounts = accounts;
    }

    @GetMapping("/catalog/preview")
    public ResponseEntity<List<CatalogService.Item>> preview(@RequestParam List<String> ids) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(catalog.preview(ids));
    }

    @GetMapping("/profiles/{profileId}/catalog")
    public CatalogService.Results search(@PathVariable long profileId,
                                         @RequestParam(required = false) String q,
                                         @RequestParam(required = false) String type,
                                         @RequestParam(required = false) String genre,
                                         @RequestParam(required = false) String language,
                                         @RequestParam(required = false) Integer year,
                                         @RequestParam(required = false) Integer page,
                                         @RequestParam(required = false) Integer size) {
        return catalog.search(accounts.requireAccountId(), profileId,
                new CatalogFilters(q, type, genre, language, year, page, size));
    }

    @GetMapping("/profiles/{profileId}/catalog/{contentId}")
    public CatalogService.Detail detail(@PathVariable long profileId, @PathVariable String contentId) {
        return catalog.detail(accounts.requireAccountId(), profileId, contentId);
    }
}
