#include "../third_party/virtualapp-upstream/lib/src/main/jni/Foundation/LimbusStamina.h"
#include <cassert>
#include <cstdio>

int main() {
    limbus_automation::StaminaSamples samples;
    int count=0, current=0, maximum=120;
    bool loggedIn=true;
    auto read=[&](int32_t &a,int32_t &b) {
        ++count;
        a=current;
        b=maximum;
        return loggedIn;
    };
    samples.poll(0,read);
    assert(count==0 && !samples.active(0));
    auto first=samples.request(true,1);
    assert(first.start && !first.value && samples.active(1));
    samples.poll(1,read);
    assert(samples.request(true,100).value==120); // 0 / 120 is valid.
    current=118;
    samples.poll(2000,read);
    assert(count==1);
    samples.poll(2001,read);
    auto second=samples.request(true,2002);
    assert(!second.start && second.value==((int64_t(118)<<32)|120));
    current=999;
    samples.poll(4001,read);
    assert(samples.request(true,4002).value==((int64_t(999)<<32)|120)); // over cap
    loggedIn=false;
    samples.poll(6001,read);
    assert(!samples.request(true,6002).value);
    loggedIn=true;
    current=-1;
    samples.poll(8001,read);
    assert(!samples.request(true,8002).value);
    current=10;
    maximum=0;
    samples.poll(10001,read);
    assert(!samples.request(true,10002).value);
    maximum=149;
    samples.poll(12001,read);
    assert(samples.request(true,12002).value);
    assert(!samples.request(true,20001).value); // paused renderer
    samples.poll(20002,read);
    assert(samples.request(true,20003).value);
    assert(!samples.request(false,20004).value);
    int previous=count;
    samples.poll(30000,read);
    assert(count==previous && !samples.active(30000));
    auto enabled=samples.request(true,30001);
    assert(enabled.start && !enabled.value);
    samples.poll(30002,read);
    assert(count==previous+1);
    samples.poll(60001,read);
    assert(count==previous+1 && !samples.active(60001)); // lost caller
    assert(samples.request(true,60001).start);
    assert(!samples.request(true,60002).value);
    std::puts("Stamina samples: opt-in, cadence, packing, bounds, logout, suspension and expiry passed");
}
