import http from "k6/http";
import { check, sleep } from "k6";

const BASE = "http://localhost:8080/employee";
const PATHS = ["/analytics", "/allEmployees", "/attendance/view", "/holidays/upcoming"];

export const options = {
    stages: [
        { duration: "30s", target: 10 },
        { duration: "1m", target: 25 },
        { duration: "1m", target: 50 },
        { duration: "30s", target: 0 },
    ],
    thresholds: {
        http_req_duration: ["p(95)<1000"],
        http_req_failed: ["rate<0.01"],
    },
};

// Runs once: log in and share the token
export function setup() {
    const res = http.post(`${BASE}/login`,
        JSON.stringify({ email: "admin@load.test", password: "Load@12345" }),
        { headers: { "Content-Type": "application/json" } });
    const token = res.status === 200 ? res.json("token") : null;
    if (!token) throw new Error(`Login failed: ${res.status} ${res.body}`);
    return { token };
}

// Each virtual user repeats this
export default function ({ token }) {
    PATHS.forEach((path) => {
        const res = http.get(BASE + path, {
            headers: { Authorization: `Bearer ${token}` },
            tags: { name: path },
        });
        check(res, { [`${path} returns 200`]: (r) => r.status === 200 });
    });
    sleep(1);
}