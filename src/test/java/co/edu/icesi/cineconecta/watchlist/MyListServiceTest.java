package co.edu.icesi.cineconecta.watchlist;

import co.edu.icesi.cineconecta.common.error.ApiException;
import co.edu.icesi.cineconecta.common.error.ErrorCodes;
import co.edu.icesi.cineconecta.common.resilience.TransientRetry;
import co.edu.icesi.cineconecta.integration.AccountDataGateway;
import co.edu.icesi.cineconecta.integration.CatalogEntry;
import co.edu.icesi.cineconecta.integration.CatalogGateway;
import co.edu.icesi.cineconecta.integration.ProfileAccess;
import co.edu.icesi.cineconecta.integration.ProfileGuard;
import co.edu.icesi.cineconecta.persistence.mongo.document.MyListItemDocument;
import co.edu.icesi.cineconecta.persistence.mongo.repository.MyListRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MyListServiceTest {
    static final long ACCOUNT = 1L;
    static final long OTHER_ACCOUNT = 2L;
    static final long PROFILE_ADULT = 15L;
    static final long PROFILE_KIDS = 16L;
    static final long PROFILE_INACTIVE = 17L;
    static final long PROFILE_FOREIGN = 21L;
    static final Instant NOW = Instant.parse("2026-11-20T10:00:00Z");

    MyListRepository repo = mock(MyListRepository.class);
    CatalogGateway catalog = mock(CatalogGateway.class);
    AccountDataGateway oracle = mock(AccountDataGateway.class);
    MyListService service;

    static CatalogEntry movie(String id, String status, int age) {
        return new CatalogEntry(id, "movie", "Título " + id, status, age, 2025,
                "https://example.org/covers/" + id + ".jpg", List.of("Drama"), 5400, null);
    }

    @BeforeEach
    void setUp() {
        service = new MyListService(repo, catalog, new ProfileGuard(oracle), new TransientRetry(3, 0),
                Clock.fixed(NOW, ZoneOffset.UTC));
        when(oracle.findProfile(PROFILE_ADULT)).thenReturn(Optional.of(new ProfileAccess(PROFILE_ADULT, ACCOUNT, 18, true)));
        when(oracle.findProfile(PROFILE_KIDS)).thenReturn(Optional.of(new ProfileAccess(PROFILE_KIDS, ACCOUNT, 7, true)));
        when(oracle.findProfile(PROFILE_INACTIVE)).thenReturn(Optional.of(new ProfileAccess(PROFILE_INACTIVE, ACCOUNT, 18, false)));
        when(oracle.findProfile(PROFILE_FOREIGN)).thenReturn(Optional.of(new ProfileAccess(PROFILE_FOREIGN, OTHER_ACCOUNT, 18, true)));
        when(repo.insert(any(MyListItemDocument.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void addsPublishedContentWithCardMetadata() {
        when(catalog.findById("CNT-1")).thenReturn(Optional.of(movie("CNT-1", "published", 12)));
        when(repo.findByProfileIdAndContentId(PROFILE_ADULT, "CNT-1")).thenReturn(Optional.empty());

        MyListService.AddResult r = service.add(ACCOUNT, PROFILE_ADULT, "CNT-1");

        assertTrue(r.created());
        assertEquals(MyListEntryView.AVAILABLE, r.entry().availability());
        assertEquals(2025, r.entry().releaseYear());
        assertEquals(12, r.entry().ageRating());
        assertEquals(List.of("Drama"), r.entry().genres());
        verify(repo).insert(any(MyListItemDocument.class));
    }

    @Test
    void addingTwiceOrWithSpacesDoesNotDuplicate() {
        Instant earlier = Instant.parse("2026-11-18T08:30:00Z");
        when(catalog.findById("CNT-1")).thenReturn(Optional.of(movie("CNT-1", "published", 12)));
        when(repo.findByProfileIdAndContentId(PROFILE_ADULT, "CNT-1"))
                .thenReturn(Optional.of(new MyListItemDocument(PROFILE_ADULT, "CNT-1", earlier)));

        MyListService.AddResult r = service.add(ACCOUNT, PROFILE_ADULT, "  CNT-1  ");

        assertFalse(r.created());
        assertEquals(earlier, r.entry().addedAt());
        verify(repo, never()).insert(any(MyListItemDocument.class));
    }

    @Test
    void concurrentAddsFromMultipleDevicesStoreSingleEntry() throws Exception {
        Map<String, MyListItemDocument> store = new ConcurrentHashMap<>();
        AtomicInteger physicalInserts = new AtomicInteger();

        MyListRepository memRepo = mock(MyListRepository.class);
        when(memRepo.findByProfileIdAndContentId(anyLong(), anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0) + ":" + inv.getArgument(1);
            return Optional.ofNullable(store.get(key));
        });
        when(memRepo.insert(any(MyListItemDocument.class))).thenAnswer(inv -> {
            MyListItemDocument doc = inv.getArgument(0);
            String key = doc.getProfileId() + ":" + doc.getContentId();
            if (store.putIfAbsent(key, doc) != null) {
                throw new DuplicateKeyException("E11000 uq_my_list_profile_content");
            }
            physicalInserts.incrementAndGet();
            return doc;
        });
        when(catalog.findById("CNT-1")).thenReturn(Optional.of(movie("CNT-1", "published", 12)));

        MyListService concurrentService = new MyListService(memRepo, catalog, new ProfileGuard(oracle),
                new TransientRetry(2, 0), Clock.fixed(NOW, ZoneOffset.UTC));

        int workers = 8;
        CountDownLatch ready = new CountDownLatch(workers);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger createdCount = new AtomicInteger();
        try (var pool = Executors.newFixedThreadPool(workers)) {
            var futures = java.util.stream.IntStream.range(0, workers).mapToObj(i -> pool.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                MyListService.AddResult res = concurrentService.add(ACCOUNT, PROFILE_ADULT, "CNT-1");
                if (res.created()) createdCount.incrementAndGet();
                return res;
            })).toList();
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            for (var f : futures) {
                assertEquals("CNT-1", f.get(5, TimeUnit.SECONDS).entry().contentId());
            }
        }

        assertEquals(1, physicalInserts.get());
        assertEquals(1, createdCount.get());
        assertEquals(1, store.size());
    }

    @Test
    void listsAreIndependentPerProfileAndEnforceEachProfileAgeRating() {
        Map<String, MyListItemDocument> store = new ConcurrentHashMap<>();
        MyListRepository memRepo = inMemoryRepository(store);
        MyListService isolatedService = new MyListService(memRepo, catalog, new ProfileGuard(oracle),
                new TransientRetry(1, 0), Clock.fixed(NOW, ZoneOffset.UTC));

        when(catalog.findById("CNT-ALL")).thenReturn(Optional.of(movie("CNT-ALL", "published", 7)));
        when(catalog.findById("CNT-15")).thenReturn(Optional.of(movie("CNT-15", "published", 15)));
        when(catalog.findByIds(any())).thenAnswer(inv -> Map.of(
                "CNT-ALL", movie("CNT-ALL", "published", 7),
                "CNT-15", movie("CNT-15", "published", 15)));

        assertTrue(isolatedService.add(ACCOUNT, PROFILE_ADULT, "CNT-ALL").created());
        assertTrue(isolatedService.add(ACCOUNT, PROFILE_ADULT, "CNT-15").created());

        // El perfil infantil empieza vacío aunque el adulto ya haya agregado títulos.
        assertTrue(isolatedService.list(ACCOUNT, PROFILE_KIDS).isEmpty());
        assertFalse(isolatedService.status(ACCOUNT, PROFILE_KIDS, "CNT-ALL").inList());

        // El mismo título apto puede agregarse de forma independiente en el perfil infantil.
        assertTrue(isolatedService.add(ACCOUNT, PROFILE_KIDS, "CNT-ALL").created());
        ApiException ageEx = assertThrows(ApiException.class,
                () -> isolatedService.add(ACCOUNT, PROFILE_KIDS, "CNT-15"));
        assertEquals(ErrorCodes.AGE_RATING_EXCEEDED, ageEx.code());

        // Quitar en el perfil adulto no altera la lista del perfil infantil.
        assertTrue(isolatedService.remove(ACCOUNT, PROFILE_ADULT, "CNT-ALL"));
        assertEquals(List.of("CNT-15"),
                isolatedService.list(ACCOUNT, PROFILE_ADULT).stream().map(MyListEntryView::contentId).toList());
        assertEquals(List.of("CNT-ALL"),
                isolatedService.list(ACCOUNT, PROFILE_KIDS).stream().map(MyListEntryView::contentId).toList());
    }

    @Test
    void changesReflectImmediatelyAcrossDevicesSharingTheProfile() {
        Map<String, MyListItemDocument> sharedAtlasStore = new ConcurrentHashMap<>();
        MyListRepository memRepo = inMemoryRepository(sharedAtlasStore);

        MyListService deviceA = new MyListService(memRepo, catalog, new ProfileGuard(oracle),
                new TransientRetry(1, 0), Clock.fixed(NOW, ZoneOffset.UTC));
        MyListService deviceB = new MyListService(memRepo, catalog, new ProfileGuard(oracle),
                new TransientRetry(1, 0), Clock.fixed(NOW.plusSeconds(30), ZoneOffset.UTC));

        when(catalog.findById("CNT-1")).thenReturn(Optional.of(movie("CNT-1", "published", 12)));
        when(catalog.findById("CNT-2")).thenReturn(Optional.of(movie("CNT-2", "published", 12)));
        when(catalog.findByIds(any())).thenReturn(Map.of(
                "CNT-1", movie("CNT-1", "published", 12),
                "CNT-2", movie("CNT-2", "published", 12)));

        deviceA.add(ACCOUNT, PROFILE_ADULT, "CNT-1");
        assertTrue(deviceB.status(ACCOUNT, PROFILE_ADULT, "CNT-1").inList());
        assertEquals(List.of("CNT-1"),
                deviceB.list(ACCOUNT, PROFILE_ADULT).stream().map(MyListEntryView::contentId).toList());

        deviceB.add(ACCOUNT, PROFILE_ADULT, "CNT-2");
        assertEquals(List.of("CNT-2", "CNT-1"),
                deviceA.list(ACCOUNT, PROFILE_ADULT).stream().map(MyListEntryView::contentId).toList());

        deviceA.remove(ACCOUNT, PROFILE_ADULT, "CNT-1");
        assertFalse(deviceB.status(ACCOUNT, PROFILE_ADULT, "CNT-1").inList());
        assertEquals(List.of("CNT-2"),
                deviceB.list(ACCOUNT, PROFILE_ADULT).stream().map(MyListEntryView::contentId).toList());
    }

    @Test
    void retiredAndDraftContentCannotBeAdded() {
        when(catalog.findById("CNT-9")).thenReturn(Optional.of(movie("CNT-9", "retired", 0)));
        when(catalog.findById("CNT-8")).thenReturn(Optional.of(movie("CNT-8", "draft", 0)));

        ApiException retiredEx = assertThrows(ApiException.class, () -> service.add(ACCOUNT, PROFILE_ADULT, "CNT-9"));
        assertEquals(ErrorCodes.CONTENT_NOT_AVAILABLE, retiredEx.code());

        ApiException draftEx = assertThrows(ApiException.class, () -> service.add(ACCOUNT, PROFILE_ADULT, "CNT-8"));
        assertEquals(ErrorCodes.CONTENT_NOT_AVAILABLE, draftEx.code());
    }

    @Test
    void listPreservesRetiredAndMissingReferencesAndMarksAgeRestrictedItemsUnavailable() {
        when(repo.findByProfileIdOrderByAddedAtDesc(PROFILE_KIDS)).thenReturn(List.of(
                new MyListItemDocument(PROFILE_KIDS, "CNT-1", NOW.plusSeconds(3)),
                new MyListItemDocument(PROFILE_KIDS, "CNT-9", NOW.plusSeconds(2)),
                new MyListItemDocument(PROFILE_KIDS, "CNT-18", NOW.plusSeconds(1)),
                new MyListItemDocument(PROFILE_KIDS, "CNT-X", NOW)));
        when(catalog.findByIds(any())).thenReturn(Map.of(
                "CNT-1", movie("CNT-1", "published", 7),
                "CNT-9", movie("CNT-9", "retired", 0),
                "CNT-18", movie("CNT-18", "published", 18)));

        List<MyListEntryView> list = service.list(ACCOUNT, PROFILE_KIDS);

        assertEquals(MyListEntryView.AVAILABLE, list.get(0).availability());
        assertTrue(list.get(0).available());

        assertEquals(MyListEntryView.RETIRED, list.get(1).availability());
        assertFalse(list.get(1).available());
        assertEquals("Título CNT-9", list.get(1).title());

        assertEquals(MyListEntryView.UNAVAILABLE, list.get(2).availability());
        assertFalse(list.get(2).available());

        assertEquals(MyListEntryView.UNAVAILABLE, list.get(3).availability());
        assertNull(list.get(3).title());
    }

    @Test
    void removeIsIdempotentAndWorksForRetiredContent() {
        when(repo.deleteByProfileIdAndContentId(PROFILE_ADULT, "CNT-9")).thenReturn(1L).thenReturn(0L);

        assertTrue(service.remove(ACCOUNT, PROFILE_ADULT, "CNT-9"));
        assertFalse(service.remove(ACCOUNT, PROFILE_ADULT, "CNT-9"));
        verifyNoInteractions(catalog);
    }

    @Test
    void verifiesProfileAuthorizationOnEveryOperationAndFailsClosedOnOutages() {
        when(oracle.findProfile(999L)).thenReturn(Optional.empty());

        for (long forbiddenProfile : List.of(PROFILE_FOREIGN, 999L)) {
            assertEquals(ErrorCodes.PROFILE_NOT_ALLOWED,
                    assertThrows(ApiException.class, () -> service.list(ACCOUNT, forbiddenProfile)).code());
            assertEquals(ErrorCodes.PROFILE_NOT_ALLOWED,
                    assertThrows(ApiException.class, () -> service.status(ACCOUNT, forbiddenProfile, "CNT-1")).code());
            assertEquals(ErrorCodes.PROFILE_NOT_ALLOWED,
                    assertThrows(ApiException.class, () -> service.add(ACCOUNT, forbiddenProfile, "CNT-1")).code());
            assertEquals(ErrorCodes.PROFILE_NOT_ALLOWED,
                    assertThrows(ApiException.class, () -> service.remove(ACCOUNT, forbiddenProfile, "CNT-1")).code());
        }

        assertEquals(ErrorCodes.PROFILE_INACTIVE,
                assertThrows(ApiException.class, () -> service.list(ACCOUNT, PROFILE_INACTIVE)).code());
        assertEquals(ErrorCodes.PROFILE_INACTIVE,
                assertThrows(ApiException.class, () -> service.status(ACCOUNT, PROFILE_INACTIVE, "CNT-1")).code());
        assertEquals(ErrorCodes.PROFILE_INACTIVE,
                assertThrows(ApiException.class, () -> service.add(ACCOUNT, PROFILE_INACTIVE, "CNT-1")).code());
        assertEquals(ErrorCodes.PROFILE_INACTIVE,
                assertThrows(ApiException.class, () -> service.remove(ACCOUNT, PROFILE_INACTIVE, "CNT-1")).code());
        verifyNoInteractions(repo, catalog);

        when(oracle.findProfile(PROFILE_ADULT)).thenThrow(new DataAccessResourceFailureException("Oracle sin conexión"));
        assertEquals(ErrorCodes.ORACLE_UNAVAILABLE,
                assertThrows(ApiException.class, () -> service.list(ACCOUNT, PROFILE_ADULT)).code());

        reset(oracle);
        when(oracle.findProfile(PROFILE_ADULT)).thenReturn(Optional.of(new ProfileAccess(PROFILE_ADULT, ACCOUNT, 18, true)));
        when(repo.findByProfileIdOrderByAddedAtDesc(PROFILE_ADULT))
                .thenThrow(new DataAccessResourceFailureException("Mongo sin conexión"));
        assertEquals(ErrorCodes.MONGO_UNAVAILABLE,
                assertThrows(ApiException.class, () -> service.list(ACCOUNT, PROFILE_ADULT)).code());
    }

    @Test
    void rejectsBlankOrOversizedContentId() {
        assertEquals(ErrorCodes.INVALID_CONTENT,
                assertThrows(ApiException.class, () -> service.add(ACCOUNT, PROFILE_ADULT, "   ")).code());
        assertEquals(ErrorCodes.INVALID_CONTENT,
                assertThrows(ApiException.class, () -> service.remove(ACCOUNT, PROFILE_ADULT, "x".repeat(129))).code());
        verifyNoInteractions(repo, catalog);
    }

    private static MyListRepository inMemoryRepository(Map<String, MyListItemDocument> store) {
        MyListRepository memRepo = mock(MyListRepository.class);
        when(memRepo.findByProfileIdAndContentId(anyLong(), anyString())).thenAnswer(inv ->
                Optional.ofNullable(store.get(inv.getArgument(0) + ":" + inv.getArgument(1))));
        when(memRepo.insert(any(MyListItemDocument.class))).thenAnswer(inv -> {
            MyListItemDocument doc = inv.getArgument(0);
            String key = doc.getProfileId() + ":" + doc.getContentId();
            if (store.putIfAbsent(key, doc) != null) {
                throw new DuplicateKeyException("E11000");
            }
            return doc;
        });
        when(memRepo.deleteByProfileIdAndContentId(anyLong(), anyString())).thenAnswer(inv ->
                store.remove(inv.getArgument(0) + ":" + inv.getArgument(1)) != null ? 1L : 0L);
        when(memRepo.findByProfileIdOrderByAddedAtDesc(anyLong())).thenAnswer(inv -> {
            long pid = inv.getArgument(0);
            return store.values().stream()
                    .filter(d -> d.getProfileId() == pid)
                    .sorted(Comparator.comparing(MyListItemDocument::getAddedAt).reversed())
                    .toList();
        });
        return memRepo;
    }
}
