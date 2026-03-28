"use client";

import { LoginForm } from "@/components/auth/login-form";

export default function LoginPage() {
  return (
    <div className="w-full max-w-md space-y-6">
      <div className="text-center space-y-2">
        <div className="inline-flex items-center justify-center w-16 h-16 rounded-2xl bg-primary/10 mb-2">
          <span className="text-3xl">🎫</span>
        </div>
        <h1 className="text-2xl font-extrabold tracking-tight text-slate-800">Ticket Booking</h1>
        <p className="text-sm text-slate-500">Enter your credentials to continue</p>
      </div>
      <LoginForm />
    </div>
  );
}
