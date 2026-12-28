import { PublicBase } from "@earendil-works/pi-roam/v1";
import { plugin, useAction, useHeld, usePageSlot } from "@earendil-works/pi-roam/v1/web";
import { pageSignIn } from "@earendil-works/pi-roam/v1/web/sign-in";
import { PublicAddressPartsAt, QrCode } from "@earendil-works/pi-roam/v1/web/things";
import { useCallback, useEffect, useMemo, useState } from "react";
import { QuickPair } from "./contract.ts";
import { connect } from "./plugin.ts";
import { regularEntry } from "./regular.ts";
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

export function RegularConnection({ preview = false }: { preview?: boolean }) {
	const base = useHeld(PublicBase, {}, ["base"]);
	const entry = regularEntry(base.kind === "ready" ? base.held.data.base : null);
	if (!entry)
		return preview ? <span>点击 Pi Remote 查看常用设备与临时连接</span> : <PublicAddressPartsAt slot="device" />;
	return (
		<div className={preview ? s.preview : undefined} data-regular-pair="">
			<strong>常用设备 · 手机和平板各扫一次</strong>
			<div className={s.code}>
				<QrCode label="Radius 常用设备入口" text={entry} />
			</div>
			<span className={preview ? undefined : s.note}>
				只含设备地址，不含登录凭据。首次请登录同一个 Radius 账号。
				{preview
					? "点击图标可切换到临时连接。"
					: "旧版提示「普通入口」时请选择「仍用普通入口登录」。以后点设备卡片；账号失效时在本机重新登录即可。"}
			</span>
		</div>
	);
}
export function QuickConnection() {
	const hold = useHeld(QuickPair, {}, []);
	const { run } = useAction();
	const [here] = useState(pageSignIn);
	const [{ code, until, pending }, setGrant] = usePageSlot(quickSlot, here);
	const [message, setMessage] = useState("");
	const ready = hold.kind === "ready" ? hold.held : null;
	const active = until > Date.now();
	const [show, setShow] = useState(active || pending);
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
	if (!ready) return null;
	return (
		<div data-quick-pair="">
			<p>
				短时授权，仅供本人临时使用。扫码即以所有者身份操作这台
				Pi，请勿转发。二维码约一分钟有效，不能用于自动续期。收起不会立即撤销授权。
			</p>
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
