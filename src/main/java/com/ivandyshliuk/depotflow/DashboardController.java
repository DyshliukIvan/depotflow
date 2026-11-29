package com.ivandyshliuk.depotflow;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
class DashboardController {
    @GetMapping({"/", "/dashboard", "/dashboard/"})
    String dashboard() {
        return "redirect:/dashboard/index.html";
    }
}
