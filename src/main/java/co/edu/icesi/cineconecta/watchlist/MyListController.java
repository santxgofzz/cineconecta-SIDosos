package co.edu.icesi.cineconecta.watchlist;

import co.edu.icesi.cineconecta.common.security.CurrentAccount;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * API de Mi lista. Las operaciones de alta y baja son idempotentes para evitar
 * duplicados ante reintentos o clics simultáneos. La cuenta siempre sale de la sesión.
 */
@RestController
@RequestMapping("/api/profiles/{profileId}/my-list")
public class MyListController {
    private final MyListService service;
    private final CurrentAccount currentAccount;

    public MyListController(MyListService service, CurrentAccount currentAccount) {
        this.service = service;
        this.currentAccount = currentAccount;
    }

    public record AddItemRequest(@NotBlank @Size(max = 128) String contentId) {}

    @GetMapping
    public ResponseEntity<List<MyListEntryView>> list(@PathVariable long profileId) {
        List<MyListEntryView> items = service.list(currentAccount.requireAccountId(), profileId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(items);
    }

    @GetMapping("/{contentId}")
    public ResponseEntity<MyListService.ItemStatus> status(@PathVariable long profileId,
                                                           @PathVariable String contentId) {
        MyListService.ItemStatus status = service.status(currentAccount.requireAccountId(), profileId, contentId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(status);
    }

    /** Alta idempotente desde formularios o clientes JSON: 201 si se agregó, 200 si ya estaba. */
    @PostMapping
    public ResponseEntity<MyListEntryView> addFromBody(@PathVariable long profileId,
                                                       @Valid @RequestBody AddItemRequest body) {
        MyListService.AddResult r = service.add(currentAccount.requireAccountId(), profileId, body.contentId());
        return ResponseEntity.status(r.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .cacheControl(CacheControl.noStore())
                .body(r.entry());
    }

    /** 201 si se agregó, 200 si ya estaba. */
    @PutMapping("/{contentId}")
    public ResponseEntity<MyListEntryView> add(@PathVariable long profileId, @PathVariable String contentId) {
        MyListService.AddResult r = service.add(currentAccount.requireAccountId(), profileId, contentId);
        return ResponseEntity.status(r.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .cacheControl(CacheControl.noStore())
                .body(r.entry());
    }

    /** 204 siempre que el estado final sea "no está en la lista". */
    @DeleteMapping("/{contentId}")
    public ResponseEntity<Void> remove(@PathVariable long profileId, @PathVariable String contentId) {
        service.remove(currentAccount.requireAccountId(), profileId, contentId);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
