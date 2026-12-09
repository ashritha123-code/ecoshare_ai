'use client';

import React, { useState, useMemo, useEffect, useCallback, useRef } from 'react';
import { onAuthStateChanged } from 'firebase/auth';
import { firebaseAuth } from '../services/firebaseClient';
import { useAuth } from '../context/AuthContext';
import { useData } from '../context/DataContext';

import Splash from '../components/screens/Splash';
import Onboarding from '../components/screens/Onboarding';
import Auth from '../components/screens/Auth';
import Dashboard from '../components/screens/Dashboard';
import DonationSystem from '../components/screens/DonationSystem';
import Requests from '../components/screens/Requests';
import ChatModule from '../components/screens/ChatModule';
import SavedResources from '../components/screens/SavedResources';
import Profile from '../components/screens/Profile';
import AdminDashboard from '../components/screens/AdminDashboard';
import MapModules from '../components/screens/MapModules';
import Settings from '../components/screens/Settings';

import LayoutShell from '../components/LayoutShell';
import GlassCard from '../components/ui/GlassCard';
import { X, Settings as SettingsIcon, AlertCircle, Bell } from 'lucide-react';

export default function Home() {
  const { currentUser, loading } = useAuth();
  const { notifications, markNotificationsRead } = useData();

  const [appState, setAppState] = useState<'splash' | 'onboarding' | 'auth' | 'app'>('splash');
  const [activeTab, setActiveTab] = useState<string>('dashboard');
  const currentUserRef = useRef(currentUser);
  currentUserRef.current = currentUser;

  const [selectedResourceId, setSelectedResourceId] = useState<string | null>(null);
  const [activeChatId, setActiveChatId] = useState<string>('');
  const [activeMapRequestId, setActiveMapRequestId] = useState<string | null>(null);
  const [showNotifications, setShowNotifications] = useState(false);

  // Guarded Firebase Auth check + 2.5s fallback so splash never hangs if Firebase is slow/offline
  useEffect(() => {
    let mounted = true;
    let unsubscribe = () => {};

    const fallbackTimer = window.setTimeout(() => {
      if (!mounted) return;
      setAppState((prev) => {
        if (prev !== 'splash') return prev;
        return currentUserRef.current || firebaseAuth.currentUser ? 'app' : 'onboarding';
      });
    }, 2500);

    try {
      unsubscribe = onAuthStateChanged(
        firebaseAuth,
        (fbUser) => {
          if (!mounted) return;
          if (!fbUser) {
            setAppState((prev) => (prev === 'app' ? 'auth' : prev));
          }
        },
        (err) => {
          console.error('Firebase onAuthStateChanged error:', err);
          if (!mounted) return;
          window.clearTimeout(fallbackTimer);
          setAppState((prev) => (prev === 'splash' ? 'onboarding' : prev));
        }
      );
    } catch (err) {
      console.error('Failed to attach Firebase onAuthStateChanged:', err);
      window.clearTimeout(fallbackTimer);
      setAppState((prev) => (prev === 'splash' ? 'onboarding' : prev));
    }

    return () => {
      mounted = false;
      window.clearTimeout(fallbackTimer);
      unsubscribe();
    };
  }, []);

  // Sync auth state cleanly inside useEffect (never during render)
  useEffect(() => {
    if (loading) return;
    if (appState === 'auth' && currentUser) {
      setAppState('app');
    } else if (appState === 'app' && !currentUser) {
      setAppState('auth');
    }
  }, [appState, currentUser, loading]);

  const handleSplashFinish = useCallback(() => {
    setAppState((prev) => {
      if (prev !== 'splash') return prev;
      return currentUserRef.current || firebaseAuth.currentUser ? 'app' : 'onboarding';
    });
  }, []);

  const unreadCount = useMemo(() => {
    return notifications.filter((n) => !n.read).length;
  }, [notifications]);

  const handleSelectResource = (id: string) => {
    setSelectedResourceId(id);
    setActiveTab('resource-detail');
  };

  const handleSelectChat = (chatId: string) => {
    setActiveChatId(chatId);
    setActiveTab('chats');
  };

  const handleSelectMap = (requestId: string) => {
    setActiveMapRequestId(requestId);
    setActiveTab('live-map');
  };

  const handleCloseNotifications = async () => {
    setShowNotifications(false);
    await markNotificationsRead();
  };

  const renderTabContent = () => {
    switch (activeTab) {
      case 'dashboard':
        return (
          <Dashboard
            onSelectResource={handleSelectResource}
            onAddListingClick={() => setActiveTab('add-resource')}
            setActiveTab={setActiveTab}
          />
        );
      case 'add-resource':
        return (
          <DonationSystem
            viewMode="add"
            onBackToDashboard={() => setActiveTab('dashboard')}
          />
        );
      case 'resource-detail':
        return (
          <DonationSystem
            viewMode="details"
            selectedResourceId={selectedResourceId || undefined}
            onBackToDashboard={() => setActiveTab('dashboard')}
            onOpenChat={handleSelectChat}
            onOpenMap={handleSelectMap}
          />
        );
      case 'requests':
        return (
          <Requests
            onSelectChat={handleSelectChat}
            onSelectMap={handleSelectMap}
            setActiveTab={setActiveTab}
          />
        );
      case 'chats':
        return <ChatModule activeChatId={activeChatId} onSelectChat={setActiveChatId} />;
      case 'saved':
        return <SavedResources onSelectResource={handleSelectResource} />;
      case 'notifications':
        return (
          <div className="max-w-2xl mx-auto space-y-6">
            <div className="flex items-center justify-between">
              <div>
                <h1 className="text-2xl font-black tracking-tight flex items-center space-x-2">
                  <Bell className="w-6 h-6 text-emerald-500" />
                  <span>Real-Time Notifications</span>
                </h1>
                <p className="text-xs text-neutral-500 font-semibold mt-1">
                  Request alerts, approval updates, messages, and expiry alerts
                </p>
              </div>
              {unreadCount > 0 && (
                <button
                  onClick={() => markNotificationsRead()}
                  className="px-4 py-2 bg-emerald-500 text-white rounded-xl text-xs font-bold"
                >
                  Mark all read
                </button>
              )}
            </div>
            <GlassCard className="p-4 divide-y divide-neutral-200/40 dark:divide-neutral-800/40">
              {notifications.length === 0 ? (
                <div className="p-8 text-center text-xs text-neutral-500">
                  No notifications yet.
                </div>
              ) : (
                notifications.map((n) => (
                  <div
                    key={n.id}
                    className={`py-4 px-2 flex justify-between items-start ${
                      !n.read ? 'bg-emerald-500/5 rounded-xl' : ''
                    }`}
                  >
                    <div>
                      <div className="text-xs font-extrabold">{n.title}</div>
                      <p className="text-xs text-gray-500 mt-0.5">{n.body}</p>
                      <span className="text-[10px] text-gray-400 mt-1 block">
                        {new Date(n.createdAt).toLocaleString()}
                      </span>
                    </div>
                    {!n.read && <span className="w-2 h-2 rounded-full bg-emerald-500 mt-1" />}
                  </div>
                ))
              )}
            </GlassCard>
          </div>
        );
      case 'profile':
        return (
          <Profile
            onBackToDashboard={() => setActiveTab('dashboard')}
            onSelectResource={handleSelectResource}
            onSelectChat={handleSelectChat}
          />
        );
      case 'admin-dashboard':
        return <AdminDashboard initialSection="overview" />;
      case 'analytics':
        return <AdminDashboard initialSection="analytics" />;
      case 'live-map':
        return (
          <MapModules
            requestId={activeMapRequestId || ''}
            onBackToRequests={() => setActiveTab('requests')}
            onSelectChat={handleSelectChat}
            setActiveTab={setActiveTab}
          />
        );
      case 'settings':
        return <Settings />;
      default:
        return (
          <Dashboard
            onSelectResource={handleSelectResource}
            onAddListingClick={() => setActiveTab('add-resource')}
            setActiveTab={setActiveTab}
          />
        );
    }
  };

  if (appState === 'splash') {
    return <Splash onFinish={handleSplashFinish} />;
  }

  if (appState === 'onboarding') {
    return <Onboarding onFinish={() => setAppState(currentUser ? 'app' : 'auth')} />;
  }

  if (appState === 'auth' || !currentUser) {
    return <Auth onAuthSuccess={() => setAppState('app')} />;
  }

  return (
    <LayoutShell
      activeTab={activeTab}
      setActiveTab={(tab) => {
        setSelectedResourceId(null);
        setActiveMapRequestId(null);
        setActiveTab(tab);
      }}
      openNotifications={() => setShowNotifications(true)}
      unreadNotificationsCount={unreadCount}
    >
      {renderTabContent()}

      {/* Floating Settings FAB */}
      <button
        onClick={() => setActiveTab('settings')}
        title="System & Firebase Settings"
        className="fixed bottom-20 md:bottom-6 right-6 z-40 p-4 bg-emerald-500 hover:bg-emerald-600 active:scale-95 text-white rounded-full shadow-2xl transition-all fab-glow"
      >
        <SettingsIcon className="w-5 h-5" />
      </button>

      {/* Slide-over Notifications Drawer */}
      {showNotifications && (
        <div className="fixed inset-0 z-50 bg-black/40 backdrop-blur-xs flex justify-end">
          <GlassCard className="w-80 h-full rounded-none flex flex-col p-6 border-l border-white/10 dark:border-black/40">
            <div className="flex items-center justify-between pb-6 border-b border-neutral-200 dark:border-neutral-850">
              <span className="font-bold text-sm">Notifications</span>
              <button
                onClick={handleCloseNotifications}
                className="p-1 hover:bg-neutral-100 dark:hover:bg-neutral-800 rounded-lg text-neutral-400"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <div className="flex-1 overflow-y-auto py-4 divide-y divide-neutral-200/50 dark:divide-neutral-850">
              {notifications.length === 0 ? (
                <div className="p-8 text-center text-xs text-neutral-500 flex flex-col items-center">
                  <AlertCircle className="w-6 h-6 mb-2 text-neutral-400" />
                  <span>No alerts found.</span>
                </div>
              ) : (
                notifications.map((notif) => (
                  <div
                    key={notif.id}
                    className={`py-4 space-y-1 text-xs ${
                      !notif.read ? 'bg-emerald-500/5 rounded-lg px-2 -mx-2' : ''
                    }`}
                  >
                    <div className="font-extrabold text-neutral-900 dark:text-white flex justify-between items-center">
                      <span>{notif.title}</span>
                      {!notif.read && (
                        <span className="w-1.5 h-1.5 bg-emerald-500 rounded-full shrink-0" />
                      )}
                    </div>
                    <p className="text-[10px] text-gray-500 leading-snug">{notif.body}</p>
                    <span className="text-[8px] text-gray-400 block pt-1 font-semibold">
                      {new Date(notif.createdAt).toLocaleTimeString([], {
                        hour: '2-digit',
                        minute: '2-digit',
                      })}
                    </span>
                  </div>
                ))
              )}
            </div>

            <button
              onClick={handleCloseNotifications}
              className="w-full py-3 bg-emerald-500 hover:bg-emerald-600 text-white rounded-xl text-xs font-bold transition-colors"
            >
              Mark all as read
            </button>
          </GlassCard>
        </div>
      )}
    </LayoutShell>
  );
}
