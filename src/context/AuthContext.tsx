'use client';

import React, { createContext, useContext, useEffect, useState } from 'react';
import { UserProfile, UserRole } from '../types';
import { ecoShareBackend } from '../services/firebase';

interface AuthContextType {
  currentUser: UserProfile | null;
  loading: boolean;
  login: (email: string, password: string) => Promise<UserProfile>;
  loginWithGoogle: (role?: UserRole) => Promise<UserProfile>;
  register: (
    email: string,
    name: string,
    phone: string,
    address: string,
    role: UserRole,
    password: string
  ) => Promise<UserProfile>;
  logout: () => Promise<void>;
  forgotPassword: (email: string) => Promise<void>;
  updateProfile: (
    name: string,
    phone: string,
    address: string,
    avatarUrl: string
  ) => Promise<UserProfile>;
  enablePushNotifications: () => Promise<string | null>;
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [currentUser, setCurrentUser] = useState<UserProfile | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;
    let unsubscribe = () => {};

    const fallbackTimer = window.setTimeout(() => {
      if (active) {
        setLoading(false);
      }
    }, 2500);

    try {
      unsubscribe = ecoShareBackend.onAuthStateChanged((user) => {
        if (!active) return;
        window.clearTimeout(fallbackTimer);
        setCurrentUser(user);
        setLoading(false);
      });
    } catch (err) {
      console.error('Auth listener setup failed:', err);
      window.clearTimeout(fallbackTimer);
      setLoading(false);
    }

    return () => {
      active = false;
      window.clearTimeout(fallbackTimer);
      unsubscribe();
    };
  }, []);

  const login = async (email: string, password: string) => {
    setLoading(true);
    try {
      const user = await ecoShareBackend.login(email, password);
      setCurrentUser(user);
      return user;
    } finally {
      setLoading(false);
    }
  };

  const loginWithGoogle = async (role: UserRole = 'receiver') => {
    setLoading(true);
    try {
      const user = await ecoShareBackend.loginWithGoogle(role);
      setCurrentUser(user);
      return user;
    } finally {
      setLoading(false);
    }
  };

  const register = async (
    email: string,
    name: string,
    phone: string,
    address: string,
    role: UserRole,
    password: string
  ) => {
    setLoading(true);
    try {
      const user = await ecoShareBackend.register(email, password, name, phone, address, role);
      setCurrentUser(user);
      return user;
    } finally {
      setLoading(false);
    }
  };

  const logout = async () => {
    setLoading(true);
    try {
      await ecoShareBackend.logout();
      setCurrentUser(null);
    } finally {
      setLoading(false);
    }
  };

  const forgotPassword = async (email: string) => {
    await ecoShareBackend.forgotPassword(email);
  };

  const updateProfile = async (
    name: string,
    phone: string,
    address: string,
    avatarUrl: string
  ) => {
    const updated = await ecoShareBackend.updateProfile(name, phone, address, avatarUrl);
    setCurrentUser(updated);
    return updated;
  };

  const enablePushNotifications = async () => {
    return ecoShareBackend.enablePushNotifications();
  };

  return (
    <AuthContext.Provider
      value={{
        currentUser,
        loading,
        login,
        loginWithGoogle,
        register,
        logout,
        forgotPassword,
        updateProfile,
        enablePushNotifications,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
}
