import http from "k6/http";
import { check } from "k6";
import exec from "k6/execution";
import { BASE, json, employeeTokens } from "./helpers.js";

// 100 employees mark attendance, 50 at a time
export const options = {
    setupTimeout: "3m",
    scenarios: { mark: { executor: "shared-iterations", vus: 50, iterations: 100 } },
    thresholds: { "http_req_duration{name:mark}": ["p(95)<2000"], checks: ["rate>0.99"] },
};

export function setup() {
    return { tokens: employeeTokens() };
}

export default function ({ tokens }) {
    const res = http.post(`${BASE}/attendance`, JSON.stringify({ otp: "123456" }),
        { ...json(tokens[exec.scenario.iterationInTest]), tags: { name: "mark" } });
    const ok = check(res, { "attendance marked": (r) => r.status === 200 });
    if (!ok && __VU === 1) console.log(res.status, res.body);
}