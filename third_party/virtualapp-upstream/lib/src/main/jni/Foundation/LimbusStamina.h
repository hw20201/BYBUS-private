#pragma once

#include <atomic>
#include <cstdint>
#include <mutex>

namespace limbus_automation {
// The host renews its opt-in while the game is running. The Unity thread only
// samples the two counters, independently of any cruise or input request.
class StaminaSamples {
    std::atomic<int64_t> until{0};
    std::mutex lock;
    int64_t sampledAt=0, value=0;
    int64_t next=0; // Unity thread only
public:
    struct Result { bool start; int64_t value; };
    bool active(int64_t now) const { return now<until.load(); }

    Result request(bool enabled,int64_t now) {
        std::lock_guard<std::mutex> guard(lock);
        const bool start=enabled&&!active(now);
        if(!enabled||start)value=0;
        until.store(enabled?now+30000:0);
        // A suspended player loop cannot report a fresh game reading.
        return {start,now-sampledAt<8000?value:0};
    }

    template<class Read> void poll(int64_t now,Read read) {
        if(now<next||!active(now))return;
        std::unique_lock<std::mutex> guard(lock,std::try_to_lock);
        if(!guard||!active(now))return;
        next=now+2000;
        sampledAt=now;
        value=0;
        int32_t current=0,maximum=0;
        if(read(current,maximum)&&current>=0&&current<=999&&maximum>=1&&maximum<=999)
            value=(int64_t(current)<<32)|maximum;
    }
};
}
