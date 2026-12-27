import { plugin, useAction, useHeld, usePageSlot } from "@earendil-works/pi-roam/v1/web";
import { pageSignIn } from "@earendil-works/pi-roam/v1/web/sign-in";
import { QrCode } from "@earendil-works/pi-roam/v1/web/things";
import { useCallback, useEffect, useMemo, useState } from "react";
import { QuickPair } from "./contract.ts";
import { connect } from "./plugin.ts";
import s from "./screen.module.css";

function QuickCode({ code, preview, until }: { code: string; preview: boolean; until: number }) {
	const parts = useMemo(() => {
		if (code.length <= 210) return [code];
		const id = until.toString(36);
		const count = Math.ceil(code.length / 180);
		return Array.from(
			{ length: count },
			(_, i) => `pi-remote:part:${id}:${i}:${count}:${code.slice(i * 180, (i + 1) * 180)}`,
		);
	}, [code, until]);
	const fits = new TextEncoder().encode(code).length <= 2331;
	const [single, setSingle] = useState(false);
	const [index, setIndex] = useState(0);
	const animated = !single && parts.length > 1;
	useEffect(() => {
		if (!animated) return;
		const timer = setInterval(() => setIndex((i) => (i + 1) % parts.length), 1500);
		return () => clearInterval(timer);
	}, [parts, animated]);
	return (
		<>
			<div className={s.code} data-quick-code={single ? "still" : "easy"} ref={preview ? undefined : centerCode}>
				<QrCode text={animated ? parts[index] : code} label="Pi remote 快速连接码" />
			</div>
			<span data-scan-tip="" className={preview ? undefined : s.note}>
				{animated
					? `易扫模式 · 第 ${index + 1} / ${parts.length} 帧，保持手机对准`
					: single
						? "静态码 · 可从手机相册识别"
						: "请用 Pi remote 扫描"}
			</span>
			{!preview && parts.length > 1 && fits && (
				<button type="button" className={s.button} onClick={() => setSingle(!single)}>
					{single ? "改用易扫码" : "改用静态码"}
				</button>
			)}
		</>
	);
}

function centerCode(node: HTMLDivElement | null) {
	node?.scrollIntoView({ block: "center" });
}

// Per sign-in, in page memory only. The Radius command returns a URL but no exact expiry.
const empty = { code: "", until: 0, pending: false };
const quickSlot = plugin(connect.name).pageSlot("quick", { initial: empty });

function Countdown({ until }: { until: number }) {
	const remaining = () => Math.max(0, Math.ceil((until - Date.now()) / 1000));
	const [seconds, setSeconds] = useState(remaining);
	useEffect(() => {
		const timer = setInterval(() => setSeconds(Math.max(0, Math.ceil((until - Date.now()) / 1000))), 1000);
		return () => clearInterval(timer);
	}, [until]);
	return (
		<span className={s.countdown} data-remaining={seconds}>
			剩余约 {seconds} 秒
		</span>
	);
}

export function QuickConnection({ preview = false }: { preview?: boolean }) {
	const hold = useHeld(QuickPair, {}, []);
	const { run } = useAction();
	const [here] = useState(pageSignIn);
	const [{ code, until, pending }, setGrant] = usePageSlot(quickSlot, here);
	const [message, setMessage] = useState("");
	const ready = hold.kind === "ready" ? hold.held : null;
	const active = until > Date.now();
	const [show, setShow] = useState(preview || active || pending);
	const issue = useCallback(async () => {
		if (!ready || pending) return;
		setMessage("");
		setGrant({ ...empty, pending: true });
		const deadline = Date.now() + 60000;
		const result = await run((ctx) => ready.plain.issue(ctx));
		if (result.kind !== "done" || !result.value.code || deadline <= Date.now()) {
			setMessage((result.kind === "done" && result.value.message) || "暂时无法生成快速连接码，请重试。");
			setGrant(empty);
			return;
		}
		setGrant({ code: result.value.code, until: deadline, pending: false });
		setTimeout(() => setGrant((current) => (current.until === deadline ? empty : current)), deadline - Date.now());
	}, [pending, ready, run, setGrant]);
	useEffect(() => {
		if (show && ready && !active && !pending && !message) void issue();
	}, [show, ready, active, pending, message, issue]);
	if (preview)
		return (
			<div data-quick-preview="" className={s.preview}>
				<div className={s.previewHeading}>
					<strong>Pi Remote · 仅供本人扫码</strong>
					{active && <Countdown until={until} />}
				</div>
				{ready && active ? (
					<QuickCode key={until} until={until} code={code} preview />
				) : (
					<span>
						{message || (hold.kind === "loading" || ready ? "正在生成快速连接码…" : "暂时无法获取快速连接码")}
					</span>
				)}
			</div>
		);
	if (!ready) return null;
	return (
		<div data-quick-pair="">
			<p>仅供本人使用。扫码即以所有者身份操作这台 Pi，请勿转发或共享。收起不会撤销授权。</p>
			{active ? (
				<>
					<QuickCode key={until} until={until} code={code} preview={false} />
					<button
						type="button"
						className={s.button}
						onClick={() => {
							setShow(false);
							setGrant(empty);
						}}
					>
						收起连接码
					</button>{" "}
					<Countdown until={until} />
				</>
			) : (
				<button
					type="button"
					className={s.primary}
					data-quick-make=""
					disabled={pending}
					onClick={() => {
						setShow(true);
						setMessage("");
					}}
				>
					{pending ? "正在申请授权…" : "生成快速连接码"}
				</button>
			)}
			{message && <output>{message}</output>}
		</div>
	);
}
