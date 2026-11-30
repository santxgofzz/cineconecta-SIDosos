package co.edu.icesi.cineconecta.watchlist;

import co.edu.icesi.cineconecta.account.AccountUserDetails;
import co.edu.icesi.cineconecta.account.AccountUserDetailsService;
import co.edu.icesi.cineconecta.common.error.ApiException;
import co.edu.icesi.cineconecta.common.error.ApiExceptionHandler;
import co.edu.icesi.cineconecta.common.error.CatalogPageErrors;
import co.edu.icesi.cineconecta.common.error.ErrorCodes;
import co.edu.icesi.cineconecta.common.resilience.TransientRetry;
import co.edu.icesi.cineconecta.common.security.AccountPrincipal;
import co.edu.icesi.cineconecta.common.security.CurrentAccount;
import co.edu.icesi.cineconecta.config.SecurityConfig;
import co.edu.icesi.cineconecta.integration.AccountDataGateway;
import co.edu.icesi.cineconecta.integration.CatalogEntry;
import co.edu.icesi.cineconecta.integration.CatalogGateway;
import co.edu.icesi.cineconecta.integration.ProfileAccess;
import co.edu.icesi.cineconecta.integration.ProfileGuard;
import co.edu.icesi.cineconecta.persistence.mongo.document.MyListItemDocument;
import co.edu.icesi.cineconecta.persistence.mongo.repository.MyListRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {MyListController.class, MyListPageController.class},
        excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import({SecurityConfig.class, CurrentAccount.class, ApiExceptionHandler.class, CatalogPageErrors.class})
class MyListControllerSecurityTest {
    @Autowired MockMvc mvc;
    @Autowired PasswordEncoder encoder;

    @MockitoBean MyListService myList;
    @MockitoBean AccountUserDetailsService accountUsers;

    record Holder(long accountId) implements AccountPrincipal {
        @Override public long getAccountId() { return accountId; }
    }

    private static UsernamePasswordAuthenticationToken holder(long accountId) {
        return new UsernamePasswordAuthenticationToken(new Holder(accountId), null,
                AuthorityUtils.createAuthorityList("ROLE_CUSTOMER"));
    }

    @Test
    void anonymousCannotReadOrMutateMyListOrOpenPage() throws Exception {
        mvc.perform(get("/api/profiles/15/my-list")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/api/profiles/15/my-list/CNT-001")).andExpect(status().is3xxRedirection());
        mvc.perform(post("/api/profiles/15/my-list").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"contentId\":\"CNT-001\"}"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(put("/api/profiles/15/my-list/CNT-001").with(csrf())).andExpect(status().is3xxRedirection());
        mvc.perform(delete("/api/profiles/15/my-list/CNT-001").with(csrf())).andExpect(status().is3xxRedirection());
        mvc.perform(get("/profiles/15/my-list")).andExpect(status().is3xxRedirection());

        verifyNoInteractions(myList);
    }

    @Test
    void adminPrincipalWithoutCustomerAccountIsRejectedOnEveryOperation() throws Exception {
        mvc.perform(get("/api/profiles/15/my-list").with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(ErrorCodes.ACCOUNT_REQUIRED));

        mvc.perform(get("/api/profiles/15/my-list/CNT-001").with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(ErrorCodes.ACCOUNT_REQUIRED));

        mvc.perform(put("/api/profiles/15/my-list/CNT-001").with(csrf()).with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(ErrorCodes.ACCOUNT_REQUIRED));

        mvc.perform(delete("/api/profiles/15/my-list/CNT-001").with(csrf()).with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(ErrorCodes.ACCOUNT_REQUIRED));

        verifyNoInteractions(myList);
    }

    @Test
    void mutatingEndpointsRequireCsrfToken() throws Exception {
        mvc.perform(post("/api/profiles/15/my-list").with(authentication(holder(1L)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"contentId\":\"CNT-001\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/profiles/15/my-list/CNT-001").with(authentication(holder(1L))))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/profiles/15/my-list/CNT-001").with(authentication(holder(1L))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(myList);
    }

    @Test
    void accountIdComesFromSessionAndNeverFromClientParameters() throws Exception {
        when(myList.list(7L, 21L))
                .thenThrow(ApiException.forbidden(ErrorCodes.PROFILE_NOT_ALLOWED, "El perfil no pertenece a tu cuenta."));

        mvc.perform(get("/api/profiles/21/my-list?accountId=2").with(authentication(holder(7L))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(ErrorCodes.PROFILE_NOT_ALLOWED));

        verify(myList).list(7L, 21L);
    }

    @Test
    void synchronizesListBetweenTwoIndependentDeviceSessions() throws Exception {
        String secret = UUID.randomUUID().toString();
        when(accountUsers.loadUserByUsername("cliente@icesi.edu.co"))
                .thenReturn(new AccountUserDetails(1L, "cliente@icesi.edu.co", encoder.encode(secret)));

        Map<String, MyListItemDocument> sharedMongo = new ConcurrentHashMap<>();
        MyListService realService = buildWiredService(sharedMongo);

        doAnswer(inv -> realService.list(inv.getArgument(0), inv.getArgument(1)))
                .when(myList).list(anyLong(), anyLong());
        doAnswer(inv -> realService.status(inv.getArgument(0), inv.getArgument(1), inv.getArgument(2)))
                .when(myList).status(anyLong(), anyLong(), anyString());
        doAnswer(inv -> realService.add(inv.getArgument(0), inv.getArgument(1), inv.getArgument(2)))
                .when(myList).add(anyLong(), anyLong(), anyString());
        doAnswer(inv -> realService.remove(inv.getArgument(0), inv.getArgument(1), inv.getArgument(2)))
                .when(myList).remove(anyLong(), anyLong(), anyString());

        MockHttpSession webSession = loginSession("cliente@icesi.edu.co", secret);
        MockHttpSession mobileSession = loginSession("cliente@icesi.edu.co", secret);

        // Dispositivo 1 (web) agrega CNT-001 -> 201 Created; reintento en móvil -> 200 OK sin duplicar.
        mvc.perform(put("/api/profiles/15/my-list/CNT-001").session(webSession).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.contentId").value("CNT-001"));

        mvc.perform(post("/api/profiles/15/my-list").session(mobileSession).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"contentId\":\"CNT-001\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contentId").value("CNT-001"));

        // Dispositivo 2 (móvil) ve de inmediato el estado actualizado y sin caché obsoleta.
        mvc.perform(get("/api/profiles/15/my-list/CNT-001").session(mobileSession))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.inList").value(true));

        mvc.perform(get("/api/profiles/15/my-list").session(mobileSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].contentId").value("CNT-001"));

        // Dispositivo 2 elimina CNT-001; Dispositivo 1 ve la lista vacía inmediatamente.
        mvc.perform(delete("/api/profiles/15/my-list/CNT-001").session(mobileSession).with(csrf()))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/profiles/15/my-list").session(webSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void pageRendersAuthorizedItemsMarksRetiredAndBlocksForeignProfile() throws Exception {
        Instant now = Instant.parse("2026-11-25T12:00:00Z");
        var active = new MyListEntryView("CNT-001", "La ruta del viento", "movie", 2024, 12,
                null, List.of("Aventura"), now, true, MyListEntryView.AVAILABLE);
        var retired = new MyListEntryView("CNT-005", "Crónica retirada", "movie", 2021, 12,
                null, List.of("Drama"), now.minusSeconds(60), false, MyListEntryView.RETIRED);

        when(myList.list(1L, 15L)).thenReturn(List.of(active, retired));
        when(myList.list(1L, 21L))
                .thenThrow(ApiException.forbidden(ErrorCodes.PROFILE_NOT_ALLOWED, "El perfil no pertenece a tu cuenta."));

        mvc.perform(get("/profiles/15/my-list").with(authentication(holder(1L))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("La ruta del viento")))
                .andExpect(content().string(containsString("Crónica retirada")))
                .andExpect(content().string(containsString("Retirado del catálogo")))
                .andExpect(content().string(not(containsString("contentId=CNT-005"))));

        mvc.perform(get("/profiles/21/my-list").with(authentication(holder(1L))))
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("El perfil no pertenece a tu cuenta.")));
    }

    private MockHttpSession loginSession(String username, String password) throws Exception {
        var result = mvc.perform(post("/login").with(csrf())
                        .param("username", username)
                        .param("password", password))
                .andExpect(status().isNoContent())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private static MyListService buildWiredService(Map<String, MyListItemDocument> store) {
        MyListRepository repo = mock(MyListRepository.class);
        when(repo.findByProfileIdAndContentId(anyLong(), anyString())).thenAnswer(inv ->
                Optional.ofNullable(store.get(inv.getArgument(0) + ":" + inv.getArgument(1))));
        when(repo.insert(any(MyListItemDocument.class))).thenAnswer(inv -> {
            MyListItemDocument doc = inv.getArgument(0);
            String key = doc.getProfileId() + ":" + doc.getContentId();
            if (store.putIfAbsent(key, doc) != null) throw new DuplicateKeyException("E11000");
            return doc;
        });
        when(repo.deleteByProfileIdAndContentId(anyLong(), anyString())).thenAnswer(inv ->
                store.remove(inv.getArgument(0) + ":" + inv.getArgument(1)) != null ? 1L : 0L);
        when(repo.findByProfileIdOrderByAddedAtDesc(anyLong())).thenAnswer(inv -> {
            long pid = inv.getArgument(0);
            return store.values().stream()
                    .filter(d -> d.getProfileId() == pid)
                    .sorted(Comparator.comparing(MyListItemDocument::getAddedAt).reversed())
                    .toList();
        });

        CatalogGateway catalog = mock(CatalogGateway.class);
        CatalogEntry c1 = new CatalogEntry("CNT-001", "movie", "La ruta del viento", "published",
                12, 2024, null, List.of("Aventura"), 5400, null);
        when(catalog.findById("CNT-001")).thenReturn(Optional.of(c1));
        when(catalog.findByIds(any())).thenReturn(Map.of("CNT-001", c1));

        AccountDataGateway oracle = mock(AccountDataGateway.class);
        when(oracle.findProfile(15L)).thenReturn(Optional.of(new ProfileAccess(15L, 1L, 18, true)));

        return new MyListService(repo, catalog, new ProfileGuard(oracle), new TransientRetry(1, 0),
                Clock.fixed(Instant.parse("2026-11-25T10:00:00Z"), ZoneOffset.UTC));
    }
}
