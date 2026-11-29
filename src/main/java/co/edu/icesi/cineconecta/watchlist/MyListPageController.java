package co.edu.icesi.cineconecta.watchlist;

import co.edu.icesi.cineconecta.common.security.CurrentAccount;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/profiles/{profileId}/my-list")
public class MyListPageController {
    private final MyListService service;
    private final CurrentAccount accounts;

    public MyListPageController(MyListService service, CurrentAccount accounts) {
        this.service = service;
        this.accounts = accounts;
    }

    @GetMapping
    public String page(@PathVariable long profileId, Model model) {
        model.addAttribute("items", service.list(accounts.requireAccountId(), profileId));
        model.addAttribute("profileId", profileId);
        return "watchlist/my-list";
    }
}
