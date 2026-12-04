import { useState, type FormEvent, type CSSProperties } from "react";
import {
  Activity, AudioLines, BrainCircuit, CheckCircle2, ChevronDown,
  Command, Cpu, Mic, Monitor, ShieldCheck, Sparkles, Terminal,
  Volume2, Wifi, Zap
} from "lucide-react";

type LogEntry = { time: string; label: string; detail: string; state: "ready" | "info" };

const initialLog: LogEntry[] = [
  { time: "SYSTEM", label: "Core initialized", detail: "JARVIS desktop shell is online.", state: "ready" },
  { time: "SYSTEM", label: "Permission boundary active", detail: "No computer actions are enabled without an approved tool.", state: "info" },
  { time: "SYSTEM", label: "Provider setup pending", detail: "Add API credentials locally to enable AI and voice services.", state: "info" }
];

export default function App() {
  const [command, setCommand] = useState("");
  const [log, setLog] = useState(initialLog);
  const [listening, setListening] = useState(false);

  function submitCommand(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const value = command.trim();
    if (!value) return;
    const time = new Intl.DateTimeFormat(undefined, { hour: "2-digit", minute: "2-digit", second: "2-digit" }).format(new Date());
    setLog((items) => [{ time, label: "Command received", detail: value, state: "info" }, ...items]);
    setCommand("");
  }

  return (
    <main className="shell">
      <aside className="rail">
        <div className="brand-mark"><span className="brand-core" /></div>
        <div className="rail-divider" />
        <button className="rail-button active" aria-label="Command center"><Command size={19} /></button>
        <button className="rail-button" aria-label="Activity"><Activity size={19} /></button>
        <button className="rail-button" aria-label="Devices"><Monitor size={19} /></button>
        <button className="rail-button" aria-label="System"><Cpu size={19} /></button>
        <div className="rail-spacer" />
        <div className="avatar">J</div>
      </aside>

      <section className="workspace">
        <header className="topbar">
          <div className="crumb"><span>JARVIS</span><span className="slash">/</span><strong>Command Center</strong></div>
          <div className="top-status"><span className="status-dot" /> SYSTEM ONLINE <span className="top-divider" /> LOCAL DESKTOP <ChevronDown size={13} /></div>
        </header>

        <div className="content">
          <section className="hero">
            <div className="eyebrow"><span className="eyebrow-line" /> PERSONAL INTELLIGENCE SYSTEM <span className="version">BUILD 0.1.0</span></div>
            <h1>At your service<span>.</span></h1>
            <p className="hero-copy">Your command interface is ready. Connect your providers to bring the intelligence layer online.</p>
          </section>

          <section className="core-layout">
            <div className="core-panel">
              <div className="panel-topline"><span>NEURAL CORE</span><span className="live-indicator"><i /> STANDBY</span></div>
              <div className={listening ? "reactor listening" : "reactor"}>
                <div className="reactor-orbit orbit-one" />
                <div className="reactor-orbit orbit-two" />
                <div className="reactor-ring ring-one" />
                <div className="reactor-ring ring-two" />
                <div className="reactor-center"><BrainCircuit size={43} strokeWidth={1.15} /></div>
                <div className="reactor-cross cross-a" /><div className="reactor-cross cross-b" />
              </div>
              <div className="core-state">{listening ? "VOICE INPUT ENABLED" : "AWAITING INSTRUCTION"}</div>
              <div className="waveform" aria-hidden="true">
                {Array.from({ length:  forty }, (_, index) => <i key={index} style={{ "--bar": 8 + ((index * 17 + 13) % 25) } as CSSProperties} />)}
              </div>
              <div className="core-foot"><span><Wifi size={13} /> LOCAL SESSION</span><span><ShieldCheck size={13} /> PERMISSIONS LOCKED</span></div>
            </div>

            <div className="side-stack">
              <div className="info-card">
                <div className="card-heading"><span className="card-icon"><Zap size={16} /></span><span>INTELLIGENCE</span><span className="tag pending">NOT CONNECTED</span></div>
                <h3>AI provider</h3><p>Connect a compatible provider through local environment settings.</p>
                <div className="card-foot"><span>Groq adapter planned</span><span className="muted">SETUP REQUIRED</span></div>
              </div>
              <div className="info-card">
                <div className="card-heading"><span className="card-icon"><AudioLines size={16} /></span><span>VOICE SYSTEM</span><span className="tag pending">STANDBY</span></div>
                <h3>Speech services</h3><p>Speech-to-text and text-to-speech are separate, replaceable providers.</p>
                <div className="card-foot"><span>Voice adapter planned</span><span className="muted">SETUP REQUIRED</span></div>
              </div>
              <div className="info-card compact-card">
                <div className="card-heading"><span className="card-icon"><ShieldCheck size={16} /></span><span>SECURITY STATUS</span><span className="tag safe">PROTECTED</span></div>
                <div className="security-line"><span>Action approval</span><strong>Required</strong></div>
                <div className="security-line"><span>Secret storage</span><strong>Local only</strong></div>
              </div>
            </div>
          </section>

          <section className="command-section">
            <div className="section-heading"><div><span className="section-kicker">INTERACTION</span><h2>Command interface</h2></div><span className="section-note"><Sparkles size={14} /> COMMANDS ARE LOGGED</span></div>
            <form className="command-box" onSubmit={submitCommand}>
              <div className="command-prompt"><span className="prompt-mark">›</span><input value={command} onChange={(event) => setCommand(event.target.value)} placeholder="Give JARVIS an instruction..." aria-label="Command input" /></div>
              <div className="command-actions">
                <button type="button" className={listening ? "icon-action selected" : "icon-action"} aria-label="Toggle voice input" onClick={() => setListening((value) => !value)}><Mic size={17} /></button>
                <button type="submit" className="send-button" disabled={!command.trim()}>SEND <span>↗</span></button>
              </div>
            </form>
            <p className="input-hint"><Terminal size={12} /> ENTER TO SUBMIT <span>·</span> VOICE INPUT UI ONLY — SPEECH PROVIDER NOT CONNECTED</p>
          </section>

          <section className="activity-section">
            <div className="section-heading"><div><span className="section-kicker">LIVE TRACE</span><h2>Execution activity</h2></div><span className="activity-count">{log.length.toString().padStart(2, "0")} EVENTS</span></div>
            <div className="activity-list">
              {log.map((entry, index) => <div className="activity-row" key={index}>
                <span className="activity-time">{entry.time}</span>
                <span className={entry.state === "ready" ? "activity-status ready" : "activity-status"}>{entry.state === "ready" ? <CheckCircle2 size={15} /> : <Activity size={15} />}</span>
                <div className="activity-copy"><strong>{entry.label}</strong><span>{entry.detail}</span></div>
                <span className="activity-kind">{entry.state === "ready" ? "READY" : "LOGGED"}</span>
              </div>)}
            </div>
          </section>
          <footer className="footer"><span>JARVIS <b>PERSONAL AGENT</b></span><span><Volume2 size={13} /> AUDIO OUTPUT NOT CONFIGURED</span></footer>
        </div>
      </section>
    </main>
  );
}

const forty = 40;