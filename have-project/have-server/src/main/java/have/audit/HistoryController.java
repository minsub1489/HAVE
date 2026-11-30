package have.audit;

import java.util.List;

import have.audit.HistoryService.ChainStatus;
import have.audit.HistoryService.EventView;
import have.audit.HistoryService.LatestStatus;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** UC09 이력 조회 진입점. */
@RestController
public class HistoryController {

    private final HistoryService history;

    public HistoryController(HistoryService history) {
        this.history = history;
    }

    @GetMapping("/api/works/{workId}/history")
    public List<EventView> getHistory(@PathVariable("workId") long workId,
            @RequestParam(name = "versionNo", required = false) Integer versionNo,
            @RequestParam(name = "type", required = false) String type) {
        return history.getHistory(workId, versionNo, type);
    }

    @GetMapping("/api/works/{workId}/status")
    public LatestStatus getLatestStatus(@PathVariable("workId") long workId) {
        return history.getLatestStatus(workId);
    }

    @GetMapping("/api/works/{workId}/history/chain")
    public ChainStatus isChainValid(@PathVariable("workId") long workId) {
        return history.isChainValid(workId);
    }
}
