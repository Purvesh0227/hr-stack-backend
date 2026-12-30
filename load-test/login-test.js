import http from "k6/http";
import { check, sleep } from "k6";

export const options = {
    stages: [
        { duration: "30s", target: 10 },
        { duration: "1m", target: 50 },
        { duration: "30s", target: 0 },
    ],
    thresholds: { http_req_duration: ["p(95)<2000"], http_req_failed: ["rate<0.01"] },
};

export default function () {
    const res = http.post("http://localhost:8080/employee/login",
        JSON.stringify({ email: `emp${(__VU % 100) + 1}@load.test`, password: "Load@12345" }),
        { headers: { "Content-Type": "application/json" } });
    check(res, { "login 200": (r) => r.status === 200 });
    sleep(1);
}