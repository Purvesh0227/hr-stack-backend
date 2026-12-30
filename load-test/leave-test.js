import http from "k6/http";
import { check } from "k6";
import exec from "k6/execution";
import { BASE, json, employeeTokens } from "./helpers.js";

// 100 employees apply for one day of leave, 25 at a time
export const options = {
    setupTimeout: "3m",
    scenarios: { apply: { executor: "shared-iterations", vus: 25, iterations: 100 } },
    thresholds: { "http_req_duration{name:apply}": ["p(95)<2000"], checks: ["rate>0.99"] },
};

export function setup() {
    return { tokens: employeeTokens() };
}

export default function ({ tokens }) {
    const body = { leaveType: "CASUAL", fromDate: "2027-01-12", toDate: "2027-01-12", reason: "Load test" };
    const res = http.post(`${BASE}/leaves`, JSON.stringify(body),
        { ...json(tokens[exec.scenario.iterationInTest]), tags: { name: "apply" } });
    const ok = check(res, { "leave applied": (r) => r.status >= 200 && r.status < 300 });
    if (!ok && __VU === 1) console.log(res.status, res.body);
}